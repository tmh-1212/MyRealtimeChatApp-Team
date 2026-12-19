package com.example.myrealtimechatapp.ui.auth

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.data.UserRepository
import com.example.myrealtimechatapp.data.UserRepositoryImpl
import com.example.myrealtimechatapp.model.User
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class AuthViewModel(
    private val userRepository: UserRepository = UserRepositoryImpl()
) : ViewModel() {

    private val auth: FirebaseAuth? by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    private val localStorageHelper by lazy { LocalStorageHelper(MyApplication.appContext) }

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isUserLoggedIn = MutableStateFlow(false)
    val isUserLoggedIn: StateFlow<Boolean> = _isUserLoggedIn.asStateFlow()

    private val _emailOrPhone = MutableStateFlow("")
    val emailOrPhone: StateFlow<String> = _emailOrPhone.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _otpCode = MutableStateFlow("")
    val otpCode: StateFlow<String> = _otpCode.asStateFlow()

    private val _verificationId = MutableStateFlow<String?>(null)
    private var autoPhoneCredential: PhoneAuthCredential? = null

    private val _isOtpSent = MutableStateFlow(false)
    val isOtpSent: StateFlow<Boolean> = _isOtpSent.asStateFlow()

    private val _isEmailUnverified = MutableStateFlow(false)
    val isEmailUnverified: StateFlow<Boolean> = _isEmailUnverified.asStateFlow()

    private val _isLoginMode = MutableStateFlow(true)
    val isLoginMode: StateFlow<Boolean> = _isLoginMode.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        auth?.let { firebaseAuth ->
            syncUserSessionState(firebaseAuth.currentUser)

            firebaseAuth.addAuthStateListener { listenerAuth ->
                syncUserSessionState(listenerAuth.currentUser)
            }
        } ?: run {
            localStorageHelper.setLoggedIn(false)
            _isUserLoggedIn.value = false
            _currentUser.value = null
        }
    }

    private fun syncUserSessionState(user: FirebaseUser?) {
        _currentUser.value = user
        if (user == null) {
            localStorageHelper.setLoggedIn(false)
            _isUserLoggedIn.value = false
            _isEmailUnverified.value = false
            return
        }

        val isPhoneUser = !user.phoneNumber.isNullOrBlank()
        val isVerifiedEmail = user.isEmailVerified

        if (isPhoneUser || isVerifiedEmail) {
            localStorageHelper.setLoggedIn(true, user.uid)
            _isUserLoggedIn.value = true
            _isEmailUnverified.value = false
            saveCurrentProfileIfNeeded(user)
        } else {
            localStorageHelper.setLoggedIn(false)
            _isUserLoggedIn.value = false
            _isEmailUnverified.value = true
        }
    }

    private fun isNetworkAvailable(): Boolean {
        return try {
            val cm = MyApplication.appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private fun saveCurrentProfileIfNeeded(user: FirebaseUser?) {
        user?.let { fUser ->
            // ONLY SAVE PROFILE TO FIRESTORE IF USER IS FULLY VERIFIED!
            val isPhoneUser = !fUser.phoneNumber.isNullOrEmpty()
            val isVerified = fUser.isEmailVerified || isPhoneUser

            if (!isVerified) return@let

            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val firestore = FirebaseFirestore.getInstance()
                    val doc = firestore.collection("users").document(fUser.uid).get().await()
                    if (doc == null || !doc.exists()) {
                        val emailVal = fUser.email ?: ""
                        val phoneVal = fUser.phoneNumber ?: ""
                        val name = if (phoneVal.isNotEmpty()) phoneVal else emailVal.substringBefore("@")
                        userRepository.saveUserProfile(
                            User(
                                id = fUser.uid,
                                email = emailVal,
                                phoneNumber = phoneVal,
                                displayName = name
                            )
                        )
                    }
                } catch (_: Exception) {}
            }
        }
    }

    fun onEmailOrPhoneChanged(value: String) {
        _emailOrPhone.value = value
        _errorMessage.value = null
        _isEmailUnverified.value = false
        resetOtpState()
    }

    fun onPasswordChanged(value: String) {
        _password.value = value
        _errorMessage.value = null
    }

    fun onOtpCodeChanged(value: String) {
        _otpCode.value = value
        _errorMessage.value = null
    }

    fun toggleAuthMode() {
        _isLoginMode.value = !_isLoginMode.value
        _errorMessage.value = null
        _isEmailUnverified.value = false
        resetOtpState()
    }

    fun setLoginMode(isLogin: Boolean) {
        _isLoginMode.value = isLogin
        _errorMessage.value = null
        _isEmailUnverified.value = false
        resetOtpState()
    }

    private fun resetOtpState() {
        _otpCode.value = ""
        _verificationId.value = null
        autoPhoneCredential = null
        _isOtpSent.value = false
    }

    fun sendPasswordResetEmail(onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        if (!isNetworkAvailable()) {
            onError("Internet connection is unavailable.")
            return
        }

        val email = _emailOrPhone.value.trim()
        if (!email.contains("@")) {
            onError("Please enter your email address to reset your password.")
            return
        }

        auth?.sendPasswordResetEmail(email)
            ?.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    onSuccess("Password reset email sent.")
                } else {
                    onError("Error: ${task.exception?.localizedMessage}")
                }
            } ?: onError("Firebase Authentication is unavailable.")
    }

    fun resendVerificationEmail() {
        if (!isNetworkAvailable()) {
            _errorMessage.value = "🌐 የኢንተርኔት ግንኙነት የለም! እባክዎን WiFi ወይም ሞባይል ዳታ ያብሩ::"
            return
        }

        auth?.currentUser?.sendEmailVerification()
            ?.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _errorMessage.value = "📧 የኢሜይል ማረጋገጫ ሊንክ እንደገና ተልኳል! እባክዎን ኢሜይልዎን ያረጋግጡ::"
                } else {
                    _errorMessage.value = "ኤረር: ${task.exception?.localizedMessage}"
                }
            }
    }

    fun checkEmailVerificationStatus() {
        if (!isNetworkAvailable()) {
            _errorMessage.value = "🌐 የኢንተርኔት ግንኙነት የለም! እባክዎን WiFi ወይም ሞባይል ዳታ ያብሩ::"
            return
        }

        _isLoading.value = true
        auth?.currentUser?.reload()?.addOnCompleteListener {
            _isLoading.value = false
            val u = auth?.currentUser
            syncUserSessionState(u)
            if (u?.isEmailVerified == false) {
                _errorMessage.value = "⚠️ ኢሜይልዎ ገና አልተረጋገጠም! እባክዎን በኢሜይልዎ የመጣውን ሊንክ ይጫኑ::"
            }
        }
    }

    fun startPhoneSmsVerification(activity: Activity) {
        if (!isNetworkAvailable()) {
            _errorMessage.value = "Internet connection is unavailable."
            return
        }

        val raw = _emailOrPhone.value.trim().replace("\\s+".toRegex(), "")
        if (raw.isBlank()) {
            _errorMessage.value = "Enter your phone number."
            return
        }

        val phone = when {
            raw.startsWith("+") -> raw
            raw.startsWith("0") -> "+251" + raw.substring(1)
            else -> "+251$raw"
        }

        if (!phone.matches(Regex("^\\+[1-9]\\d{7,14}$"))) {
            _errorMessage.value = "Enter a valid phone number with country code."
            return
        }

        val activeAuth = auth
        if (activeAuth == null) {
            _errorMessage.value = "Firebase Authentication is unavailable."
            return
        }

        resetOtpState()
        _isLoading.value = true
        _errorMessage.value = null

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                autoPhoneCredential = credential
                signInWithPhoneCredential(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                _isLoading.value = false
                resetOtpState()
                _errorMessage.value = e.localizedMessage ?: "Phone verification failed."
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                _isLoading.value = false
                _verificationId.value = verificationId
                _isOtpSent.value = true
                _errorMessage.value = "SMS verification code sent."
            }

            override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                _verificationId.value = verificationId
                _isLoading.value = false
            }
        }

        try {
            val options = PhoneAuthOptions.newBuilder(activeAuth)
                .setPhoneNumber(phone)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
                .build()

            PhoneAuthProvider.verifyPhoneNumber(options)
        } catch (e: Exception) {
            _isLoading.value = false
            resetOtpState()
            _errorMessage.value = e.localizedMessage ?: "Could not start phone verification."
        }
    }

    fun verifyOtpAndSignIn() {
        if (!isNetworkAvailable()) {
            _errorMessage.value = "Internet connection is unavailable."
            return
        }

        val code = _otpCode.value.trim()
        val verificationId = _verificationId.value

        if (!code.matches(Regex("^\\d{6}$"))) {
            _errorMessage.value = "Enter the 6-digit SMS code."
            return
        }

        if (verificationId.isNullOrBlank()) {
            _errorMessage.value = "Request a new SMS verification code."
            return
        }

        try {
            val credential = PhoneAuthProvider.getCredential(verificationId, code)
            signInWithPhoneCredential(credential)
        } catch (e: Exception) {
            _errorMessage.value = e.localizedMessage ?: "Invalid verification code."
        }
    }

    private fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
        val activeAuth = auth
        if (activeAuth == null) {
            _isLoading.value = false
            _errorMessage.value = "Firebase Authentication is unavailable."
            return
        }

        _isLoading.value = true
        activeAuth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                _isLoading.value = false

                if (task.isSuccessful) {
                    val user = activeAuth.currentUser
                    if (user == null || user.phoneNumber.isNullOrBlank()) {
                        _errorMessage.value = "Firebase did not return a verified phone account."
                        return@addOnCompleteListener
                    }

                    localStorageHelper.addRegisteredPhone(user.phoneNumber!!)
                    syncUserSessionState(user)
                    resetOtpState()
                    _errorMessage.value = null
                } else {
                    _errorMessage.value =
                        task.exception?.localizedMessage ?: "Phone sign-in failed. Check the SMS code."
                }
            }
    }

    fun authenticate(activity: Activity? = null) {
        if (!isNetworkAvailable()) {
            _errorMessage.value = "Internet connection is unavailable."
            return
        }

        val input = _emailOrPhone.value.trim()
        if (input.isBlank()) {
            _errorMessage.value = "Enter your email address or phone number."
            return
        }

        if (!input.contains("@")) {
            if (_isOtpSent.value) {
                verifyOtpAndSignIn()
            } else if (activity != null) {
                startPhoneSmsVerification(activity)
            } else {
                _errorMessage.value = "Phone verification requires an Activity."
            }
            return
        }

        if (_isLoginMode.value) {
            performDirectSignIn()
        } else {
            performEmailRegistration()
        }
    }

    private fun performDirectSignIn() {
        val email = _emailOrPhone.value.trim()
        val password = _password.value.trim()

        if (!email.contains("@")) {
            _errorMessage.value = "Enter your email address to sign in."
            return
        }
        if (password.isEmpty()) {
            _errorMessage.value = "Enter your password."
            return
        }
        if (password.length < 6) {
            _errorMessage.value = "Password must contain at least 6 characters."
            return
        }

        val activeAuth = auth
        if (activeAuth == null) {
            _errorMessage.value = "Firebase Authentication is unavailable."
            return
        }

        _isLoading.value = true
        _errorMessage.value = null

        activeAuth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                _isLoading.value = false
                if (!task.isSuccessful) {
                    val ex = task.exception
                    _errorMessage.value = when {
                        !isNetworkAvailable() -> "Internet connection is unavailable."
                        ex is FirebaseAuthInvalidUserException ->
                            "No account found for this email. Please register first."
                        ex is FirebaseAuthInvalidCredentialsException ->
                            "Incorrect email or password."
                        else -> ex?.localizedMessage ?: "Email sign-in failed."
                    }
                } else {
                    val user = activeAuth.currentUser
                    syncUserSessionState(user)
                }
            }
    }

    private fun performEmailRegistration() {
        val inputVal = _emailOrPhone.value.trim()
        val passVal = _password.value.trim()

        val activeAuth = auth
        if (activeAuth == null) {
            _errorMessage.value = "Firebase አልተገናኘም"
            return
        }

        if (inputVal.isEmpty() || passVal.isEmpty()) {
            _errorMessage.value = "እባክዎን ኢሜይል እና የይለፍ ቃል ያስገቡ!"
            return
        }

        if (passVal.length < 6) {
            _errorMessage.value = "🔑 የይለፍ ቃል ከ6 ፊደላት/ቁጥሮች ማነስ የለበትም!"
            return
        }

        _isLoading.value = true
        _errorMessage.value = null

        activeAuth.createUserWithEmailAndPassword(inputVal, passVal)
            .addOnCompleteListener { task ->
                _isLoading.value = false
                if (!task.isSuccessful) {
                    _errorMessage.value = "⚠️ ይህ ኢሜይል አስቀድሞ ተመዝግቧል! እባክዎን 'Sign In' የሚለውን መርጠው ይግቡ::"
                    _isLoginMode.value = true
                } else {
                    val u = activeAuth.currentUser
                    if (u != null) {
                        u.sendEmailVerification()
                        syncUserSessionState(u)
                        _errorMessage.value = "📧 የመመዝገቢያ ማረጋገጫ ሊንክ ወደ ኢሜይልዎ ተልኳል! እባክዎን በኢሜይልዎ የመጣውን ሊንክ ይጫኑ::"
                    }
                }
            }
    }

    fun signOut() {
        localStorageHelper.setLoggedIn(false)
        _isUserLoggedIn.value = false
        _isEmailUnverified.value = false
        _currentUser.value = null
        try {
            auth?.signOut()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
