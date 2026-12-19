package com.example.myrealtimechatapp.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(val code: String, val displayName: String, val flag: String) {
    AMARINYA("am", "አማርኛ", "🇪🇹"),
    ENGLISH("en", "English", "🇺🇸"),
    OROMOO("om", "Afaan Oromoo", "🇪🇹"),
    TIGRINYA("ti", "ትግርኛ", "🇪🇹"),
    SOMALI("so", "Soomaali", "🇸🇴"),
    GEDEO("gd", "ጌዴኦፉ", "🇪🇹"),
    ARABIC("ar", "العربية", "🇸🇦"),
    FRENCH("fr", "Français", "🇫🇷")
}

class LanguageManager(context: Context) {

    private val prefs = context.getSharedPreferences("app_language_prefs", Context.MODE_PRIVATE)

    private val _currentLanguage = MutableStateFlow(getSavedLanguage())
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()

    private fun getSavedLanguage(): AppLanguage {
        val code = prefs.getString("selected_language_code", AppLanguage.AMARINYA.code)
        return AppLanguage.entries.find { it.code == code } ?: AppLanguage.AMARINYA
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString("selected_language_code", language.code).apply()
        _currentLanguage.value = language
    }

    fun getString(key: String, language: AppLanguage = _currentLanguage.value): String {
        return translations[key]?.get(language)
            ?: translations[key]?.get(AppLanguage.ENGLISH)
            ?: translations[key]?.get(AppLanguage.AMARINYA)
            ?: key
    }

    companion object {
        val translations = mapOf(
            "add_contact_dialog_title" to mapOf(
                AppLanguage.AMARINYA to "➕ ተጠቃሚ ጨምር",
                AppLanguage.ENGLISH to "➕ Add Contact",
                AppLanguage.OROMOO to "➕ Nama Dabali",
                AppLanguage.TIGRINYA to "➕ ተጠቃሚ ወስኹ",
                AppLanguage.SOMALI to "➕ Ku dar Xiriir",
                AppLanguage.GEDEO to "➕ Nama Dabali",
                AppLanguage.ARABIC to "➕ إضافة جهة اتصال",
                AppLanguage.FRENCH to "➕ Ajouter un Contact"
            ),
            "add_contact_prompt" to mapOf(
                AppLanguage.AMARINYA to "የተመዘገበ ተጠቃሚ @username፣ ስልክ ቁጥር ወይም ኢሜይል ያስገቡ (ለምሳሌ፦ @tttmm ወይም 0911223344)፦",
                AppLanguage.ENGLISH to "Enter registered @username, phone number or email (e.g. @tttmm or 0911223344):",
                AppLanguage.OROMOO to "Maqaa @username, lakkoofsa bilbilaa ykn imeelii galchaa (fkn. @tttmm ykn 0911223344):",
                AppLanguage.TIGRINYA to "ተመዝጋቢ @username፣ ቁጽሪ ስልኪ ወይ ኢሜይል ኣእትዉ (ንኣብነት፦ @tttmm ወይ 0911223344)፦",
                AppLanguage.SOMALI to "Geli @username, lambar telefoon ama e-mail (tusaale: @tttmm ama 0911223344):",
                AppLanguage.GEDEO to "@username, phone Woy email borressi (fkn. @tttmm Woy 0911223344):",
                AppLanguage.ARABIC to "أدخل اسم المستخدم @username أو رقم الهاتف أو البريد الإلكتروني (مثال: @tttmm):",
                AppLanguage.FRENCH to "Entrez le @nomdutilisateur, numéro ou e-mail (ex: @tttmm ou 0911223344) :"
            ),
            "add_and_chat" to mapOf(
                AppLanguage.AMARINYA to "ጨምርና ቻት ጀምር",
                AppLanguage.ENGLISH to "Add & Chat",
                AppLanguage.OROMOO to "Dabali & Haasa'i",
                AppLanguage.TIGRINYA to "ወስኹን ቻት ጀምሩን",
                AppLanguage.SOMALI to "Ku dar & Sheekayso",
                AppLanguage.GEDEO to "Dabali & Chate Assi",
                AppLanguage.ARABIC to "إضافة والدردشة",
                AppLanguage.FRENCH to "Ajouter et Discuter"
            ),
            "cancel" to mapOf(
                AppLanguage.AMARINYA to "ሰርዝ",
                AppLanguage.ENGLISH to "Cancel",
                AppLanguage.OROMOO to "Haqi",
                AppLanguage.TIGRINYA to "ሰርዝ",
                AppLanguage.SOMALI to "Kani",
                AppLanguage.GEDEO to "Hassi",
                AppLanguage.ARABIC to "إلغاء",
                AppLanguage.FRENCH to "Annuler"
            ),
            "sms_code_sent" to mapOf(
                AppLanguage.AMARINYA to "📨 ባለ 6-አሃዝ የ SMS ማረጋገጫ ኮድ ተልኳል!",
                AppLanguage.ENGLISH to "📨 6-Digit SMS OTP Code sent!",
                AppLanguage.OROMOO to "📨 Koodiin SMS 6-digit ergameera!",
                AppLanguage.TIGRINYA to "📨 ናይ 6-አሃዝ SMS መረጋገצי ኮድ ተላኺኡ!",
                AppLanguage.SOMALI to "📨 Nambarka SMS 6-digit wuu xaqiijiyay!",
                AppLanguage.GEDEO to "📨 SMS Code 6-Digit ergame!",
                AppLanguage.ARABIC to "📨 تم إرسال رمز تحقق SMS المكون من 6 أرقام!",
                AppLanguage.FRENCH to "📨 Code SMS à 6 chiffres envoyé !"
            ),
            "new_group" to mapOf(
                AppLanguage.AMARINYA to "አዲስ ቡድን",
                AppLanguage.ENGLISH to "New Group",
                AppLanguage.OROMOO to "Garee Haaraa",
                AppLanguage.TIGRINYA to "ሓዱሽ ጉጅለ",
                AppLanguage.SOMALI to "Koox Cusub",
                AppLanguage.GEDEO to "Group Haaraa",
                AppLanguage.ARABIC to "مجموعة جديدة",
                AppLanguage.FRENCH to "Nouveau Groupe"
            ),
            "profile_saved_success" to mapOf(
                AppLanguage.AMARINYA to "የተሳካ ማስተካከያ ተፈፅሟል!",
                AppLanguage.ENGLISH to "Profile updated successfully!",
                AppLanguage.OROMOO to "Profaayiliin milkaa'inaan haaromeera!",
                AppLanguage.TIGRINYA to "ፕሮፋይል ብዓወት ተመሓይሹልኩም!",
                AppLanguage.SOMALI to "Profaayilka si guul leh ayaa loo cusbooneysiiyay!",
                AppLanguage.GEDEO to "Profile sirriiti asqamti!",
                AppLanguage.ARABIC to "تم تحديث الملف الشخصي بنجاح!",
                AppLanguage.FRENCH to "Profil mis à jour avec succès !"
            ),
            "app_title" to mapOf(
                AppLanguage.AMARINYA to "ሐበሻ ቻት",
                AppLanguage.ENGLISH to "Habesha Chat",
                AppLanguage.OROMOO to "Habesha Chat",
                AppLanguage.TIGRINYA to "ሓበሻ ቻት",
                AppLanguage.SOMALI to "Habesha Chat",
                AppLanguage.GEDEO to "Habesha Chat",
                AppLanguage.ARABIC to "دردشة حبشة",
                AppLanguage.FRENCH to "Habesha Chat"
            ),
            "cloud_backup_title" to mapOf(
                AppLanguage.AMARINYA to "የቻቶች መጠባበቂያ:",
                AppLanguage.ENGLISH to "Cloud Chat Backup & Restore:",
                AppLanguage.OROMOO to "Qabduu Chate Cloud:",
                AppLanguage.TIGRINYA to "ዓቃቢ ቻት Cloud:",
                AppLanguage.SOMALI to "Kaydka Wada Sheekaysiga Cloud:",
                AppLanguage.GEDEO to "Cloud Chat Backup:",
                AppLanguage.ARABIC to "النسخ الاحتياطي للدردشة السحابية:",
                AppLanguage.FRENCH to "Sauvegarde et Restauration du Chat Cloud :"
            ),
            "forgot_password" to mapOf(
                AppLanguage.AMARINYA to "የይለፍ ቃል ረሱ?",
                AppLanguage.ENGLISH to "Forgot Password?",
                AppLanguage.OROMOO to "Jecha darbii dagattanii?",
                AppLanguage.TIGRINYA to "ምስጢራዊ ቓል ረሲዕኩም?",
                AppLanguage.SOMALI to "Miyaad haray erayga sirta ah?",
                AppLanguage.GEDEO to "Password hassitti?",
                AppLanguage.ARABIC to "هل نسيت كلمة المرور؟",
                AppLanguage.FRENCH to "Mot de passe oublié ?"
            ),
            "sync_contacts_btn" to mapOf(
                AppLanguage.AMARINYA to "🔄 አመሳስል",
                AppLanguage.ENGLISH to "🔄 Sync Contacts",
                AppLanguage.OROMOO to "🔄 Wal-saffisi",
                AppLanguage.TIGRINYA to "🔄 ኣመዛዝኑ",
                AppLanguage.SOMALI to "🔄 Isku xidh",
                AppLanguage.GEDEO to "🔄 Sync",
                AppLanguage.ARABIC to "🔄 مزامنة",
                AppLanguage.FRENCH to "🔄 Synchroniser"
            ),
            "add_by_phone_btn" to mapOf(
                AppLanguage.AMARINYA to "➕ በስልክ ጨምር",
                AppLanguage.ENGLISH to "➕ Add by Phone",
                AppLanguage.OROMOO to "➕ Bilbilaan Dabali",
                AppLanguage.TIGRINYA to "➕ ብስልኪ ወስኹ",
                AppLanguage.SOMALI to "➕ Ku dar Telefoon",
                AppLanguage.GEDEO to "➕ Phone-ni Dabali",
                AppLanguage.ARABIC to "➕ إضافة بواسطة الهاتف",
                AppLanguage.FRENCH to "➕ Ajouter par Tél"
            ),
            "login_instructions_phone" to mapOf(
                AppLanguage.AMARINYA to "ለመግባት ስልክ ቁጥር ወይም ኢሜይል ያስገቡ",
                AppLanguage.ENGLISH to "Enter phone number or email to sign in",
                AppLanguage.OROMOO to "Seenuuf lakkoofsa bilbilaa ykn imeelii galchaa",
                AppLanguage.TIGRINYA to "ንኣቱ ቁጽሪ ስልኪ ወይ ኢሜይል ኣእትዉ",
                AppLanguage.SOMALI to "Geli lambarka telefoonka ama e-mailka si aad u gasho",
                AppLanguage.GEDEO to "E'ate phone Woy email borressi",
                AppLanguage.ARABIC to "أدخل رقم الهاتف أو البريد الإلكتروني لتسجيل الدخول",
                AppLanguage.FRENCH to "Entrez votre numéro de téléphone ou e-mail"
            ),
            "register_instructions_phone" to mapOf(
                AppLanguage.AMARINYA to "ለመመዝገብ ስልክ ቁጥር ወይም ኢሜይል ያስገቡ",
                AppLanguage.ENGLISH to "Enter phone number or email to register",
                AppLanguage.OROMOO to "Galmaa'uuf lakkoofsa bilbilaa ykn imeelii galchaa",
                AppLanguage.TIGRINYA to "ንምምዝጋብ ቁጽሪ ስልኪ ወይ ኢሜይል ኣእትዉ",
                AppLanguage.SOMALI to "Geli lambarka telefoonka ama e-mailka si aad u qoratid",
                AppLanguage.GEDEO to "Mane dagga phone Woy email borressi",
                AppLanguage.ARABIC to "أدخل رقم الهاتف أو البريد الإلكتروني للتسجيل",
                AppLanguage.FRENCH to "Entrez votre numéro de téléphone ou e-mail"
            ),
            "phone_or_email_label" to mapOf(
                AppLanguage.AMARINYA to "ስልክ ቁጥር ወይም ኢሜይል",
                AppLanguage.ENGLISH to "Phone Number or Email",
                AppLanguage.OROMOO to "Lakkoofsa Bilbilaa ykn Imeelii",
                AppLanguage.TIGRINYA to "ቁጽሪ ስልኪ ወይ ኢሜይል",
                AppLanguage.SOMALI to "Lambar Telefoon ama E-mail",
                AppLanguage.GEDEO to "Phone Woy Email",
                AppLanguage.ARABIC to "رقم الهاتف أو البريد الإلكتروني",
                AppLanguage.FRENCH to "Numéro de téléphone ou E-mail"
            ),
            "fast_login_btn" to mapOf(
                AppLanguage.AMARINYA to "🚀 በ 1-Click አስገባኝ",
                AppLanguage.ENGLISH to "🚀 1-Click Fast Login",
                AppLanguage.OROMOO to "🚀 1-Click Seensa Saffisaa",
                AppLanguage.TIGRINYA to "🚀 ብ 1-Click ቅልጡፍ እተዉ",
                AppLanguage.SOMALI to "🚀 1-Click Soo Galis Fudud",
                AppLanguage.GEDEO to "🚀 1-Click Fast Login",
                AppLanguage.ARABIC to "🚀 دخول سريع بنقرة واحدة",
                AppLanguage.FRENCH to "🚀 Connexion Rapide en 1 Clic"
            ),
            "welcome_login" to mapOf(
                AppLanguage.AMARINYA to "እንኳን ደህና መጡ! 👋",
                AppLanguage.ENGLISH to "Welcome Back! 👋",
                AppLanguage.OROMOO to "Baga Nagaan Dhuftan! 👋",
                AppLanguage.TIGRINYA to "እንቋዕ ብደሓን መጻእኩም! 👋",
                AppLanguage.SOMALI to "Ku soo dhawoow! 👋",
                AppLanguage.GEDEO to "Naga'aani Dage! 👋",
                AppLanguage.ARABIC to "مرحبًا بك من جديد! 👋",
                AppLanguage.FRENCH to "Bienvenue à nouveau ! 👋"
            ),
            "welcome_register" to mapOf(
                AppLanguage.AMARINYA to "አዲስ መለያ ይክፈቱ 📝",
                AppLanguage.ENGLISH to "Create an Account 📝",
                AppLanguage.OROMOO to "Akkaawuntii Haaraa Banadhu 📝",
                AppLanguage.TIGRINYA to "ሓዱሽ ሕሳብ ክፈቱ 📝",
                AppLanguage.SOMALI to "Abaabula Akaoon Cusub 📝",
                AppLanguage.GEDEO to "Account Haaraa Cusi 📝",
                AppLanguage.ARABIC to "إنشاء حساب جديد 📝",
                AppLanguage.FRENCH to "Créer un Compte 📝"
            ),
            "email_label" to mapOf(
                AppLanguage.AMARINYA to "ኢሜይል",
                AppLanguage.ENGLISH to "Email",
                AppLanguage.OROMOO to "Imeelii",
                AppLanguage.TIGRINYA to "ኢሜይል",
                AppLanguage.SOMALI to "E-mail",
                AppLanguage.GEDEO to "Email",
                AppLanguage.ARABIC to "البريد الإلكتروني",
                AppLanguage.FRENCH to "E-mail"
            ),
            "password_label" to mapOf(
                AppLanguage.AMARINYA to "የይለፍ ቃል",
                AppLanguage.ENGLISH to "Password",
                AppLanguage.OROMOO to "Jecha Darbii",
                AppLanguage.TIGRINYA to "ምስጢራዊ ቓል",
                AppLanguage.SOMALI to "Erayga sirta ah",
                AppLanguage.GEDEO to "Password",
                AppLanguage.ARABIC to "كلمة المرور",
                AppLanguage.FRENCH to "Mot de passe"
            ),
            "sign_in_button" to mapOf(
                AppLanguage.AMARINYA to "ይግቡ",
                AppLanguage.ENGLISH to "Sign In",
                AppLanguage.OROMOO to "Seeni",
                AppLanguage.TIGRINYA to "እተዉ",
                AppLanguage.SOMALI to "Gali",
                AppLanguage.GEDEO to "E'i",
                AppLanguage.ARABIC to "تسجيل الدخول",
                AppLanguage.FRENCH to "Se connecter"
            ),
            "register_button" to mapOf(
                AppLanguage.AMARINYA to "ይመዝገቡ",
                AppLanguage.ENGLISH to "Register",
                AppLanguage.OROMOO to "Galmaa'i",
                AppLanguage.TIGRINYA to "ተመዝገቡ",
                AppLanguage.SOMALI to "Is-dhiib",
                AppLanguage.GEDEO to "Galma'i",
                AppLanguage.ARABIC to "إنشاء حساب",
                AppLanguage.FRENCH to "S'inscrire"
            ),
            "profile_title" to mapOf(
                AppLanguage.AMARINYA to "የፕሮፋይል ማስተካከያ",
                AppLanguage.ENGLISH to "Profile Settings",
                AppLanguage.OROMOO to "Qindaimoota Profaayilii",
                AppLanguage.TIGRINYA to "ምድላዋት ፕሮፋይል",
                AppLanguage.SOMALI to "Togagga Profaayilka",
                AppLanguage.GEDEO to "Profile Settings",
                AppLanguage.ARABIC to "إعدادات الملف الشخصي",
                AppLanguage.FRENCH to "Paramètres du Profil"
            ),
            "change_avatar_hint" to mapOf(
                AppLanguage.AMARINYA to "የፕሮፋይል ፎቶ ለመቀየር ይጫኑ",
                AppLanguage.ENGLISH to "Tap to change profile picture",
                AppLanguage.OROMOO to "Suuraa profaayilii jijjiiruuf tuqi",
                AppLanguage.TIGRINYA to "ስእሊ ፕሮፋይል ንምቕያር ጠውቁ",
                AppLanguage.SOMALI to "Taabo si aad u beddesho sawirka profaayilka",
                AppLanguage.GEDEO to "Profile photo jijjirate tuqi",
                AppLanguage.ARABIC to "انقر لتغيير صورة الملف الشخصي",
                AppLanguage.FRENCH to "Appuyez pour changer la photo de profil"
            ),
            "display_name_label" to mapOf(
                AppLanguage.AMARINYA to "የመጠሪያ ስም",
                AppLanguage.ENGLISH to "Display Name",
                AppLanguage.OROMOO to "Maqaa Mul'atu",
                AppLanguage.TIGRINYA to "መጸወዒ ስም",
                AppLanguage.SOMALI to "Magaca Muuqda",
                AppLanguage.GEDEO to "Su'me",
                AppLanguage.ARABIC to "الاسم المعروض",
                AppLanguage.FRENCH to "Nom d'affichage"
            ),
            "email_read_only" to mapOf(
                AppLanguage.AMARINYA to "ኢሜይል (ሊቀየር አይችልም)",
                AppLanguage.ENGLISH to "Email (Read Only)",
                AppLanguage.OROMOO to "Imeelii (Dubbisuuf qofa)",
                AppLanguage.TIGRINYA to "ኢሜይል (ንንምንባብ ጥራሕ)",
                AppLanguage.SOMALI to "E-mail (Keliya akhris)",
                AppLanguage.GEDEO to "Email (Read Only)",
                AppLanguage.ARABIC to "البريد الإلكتروني (القراءة فقط)",
                AppLanguage.FRENCH to "E-mail (Lecture seule)"
            ),
            "save_profile" to mapOf(
                AppLanguage.AMARINYA to "አስቀምጥ",
                AppLanguage.ENGLISH to "Save Profile",
                AppLanguage.OROMOO to "Olkaa'i",
                AppLanguage.TIGRINYA to "ዓቅብ",
                AppLanguage.SOMALI to "Keydi",
                AppLanguage.GEDEO to "Asqamti",
                AppLanguage.ARABIC to "حفظ الملف الشخصي",
                AppLanguage.FRENCH to "Enregistrer"
            ),
            "contacts" to mapOf(
                AppLanguage.AMARINYA to "ተጠቃሚዎች",
                AppLanguage.ENGLISH to "Contacts",
                AppLanguage.OROMOO to "Namoota",
                AppLanguage.TIGRINYA to "ተጠቀምቲ",
                AppLanguage.SOMALI to "Xiriirada",
                AppLanguage.GEDEO to "Mane Dagga",
                AppLanguage.ARABIC to "جهات الاتصال",
                AppLanguage.FRENCH to "Contacts"
            ),
            "select_contact_subtitle" to mapOf(
                AppLanguage.AMARINYA to "ለመላላክ ተጠቃሚ ወይም ቡድን ይምረጡ",
                AppLanguage.ENGLISH to "Select a user or group to chat",
                AppLanguage.OROMOO to "Madaalaa haasa'uuf nama fi garee filadhaa",
                AppLanguage.TIGRINYA to "ክትዛረቡ ተጠቃሚ ወይ ጉጅለ ሕረዩ",
                AppLanguage.SOMALI to "Dooro isticmaale ama koox aad la sheekaysato",
                AppLanguage.GEDEO to "Chate assatee nama filadha",
                AppLanguage.ARABIC to "اختر مستخدمًا أو مجموعة للدردشة",
                AppLanguage.FRENCH to "Sélectionnez un utilisateur ou un groupe"
            ),
            "search_placeholder" to mapOf(
                AppLanguage.AMARINYA to "ተጠቃሚ ወይም ቡድን ፈልግ...",
                AppLanguage.ENGLISH to "Search user or group...",
                AppLanguage.OROMOO to "Nama fi garee barbaadi...",
                AppLanguage.TIGRINYA to "ተጠቃሚ ወይ ጉጅለ ደልዩ...",
                AppLanguage.SOMALI to "Raadi isticmaale ama koox...",
                AppLanguage.GEDEO to "Nama woy kuta barbaadi...",
                AppLanguage.ARABIC to "ابحث عن مستخدم أو مجموعة...",
                AppLanguage.FRENCH to "Rechercher un utilisateur ou un groupe..."
            ),
            "public_room_title" to mapOf(
                AppLanguage.AMARINYA to "🌐 የሕዝብ ቻት ክፍል",
                AppLanguage.ENGLISH to "🌐 Public Chat Room",
                AppLanguage.OROMOO to "🌐 Kutaa Haasaa Uummataa",
                AppLanguage.TIGRINYA to "🌐 ናይ ህዝቢ ቻት ክፍሊ",
                AppLanguage.SOMALI to "🌐 Qolka Wada sheekaysiga Dadweynaha",
                AppLanguage.GEDEO to "🌐 Dagga Chate Kutaa",
                AppLanguage.ARABIC to "🌐 غرفة الدردشة العامة",
                AppLanguage.FRENCH to "🌐 Salon de Chat Public"
            ),
            "public_room_subtitle" to mapOf(
                AppLanguage.AMARINYA to "ከሁሉም ተጠቃሚዎች ጋር በጋራ መላላኪያ",
                AppLanguage.ENGLISH to "Group messaging with everyone",
                AppLanguage.OROMOO to "Nama hundumaa wajjin haasa'i",
                AppLanguage.TIGRINYA to "ምስ ኩሎም ተጠቀምቲ ብሓባር ንምዝራብ",
                AppLanguage.SOMALI to "Wada sheekaysiga qof kasta",
                AppLanguage.GEDEO to "Mane daggasi wajjiin chate assate",
                AppLanguage.ARABIC to "دردشة جماعية مع الجميع",
                AppLanguage.FRENCH to "Messagerie de groupe avec tout le monde"
            ),
            "enter_button" to mapOf(
                AppLanguage.AMARINYA to "ግባ 🚀",
                AppLanguage.ENGLISH to "Enter 🚀",
                AppLanguage.OROMOO to "Seeni 🚀",
                AppLanguage.TIGRINYA to "እተዉ 🚀",
                AppLanguage.SOMALI to "Gal 🚀",
                AppLanguage.GEDEO to "E'i 🚀",
                AppLanguage.ARABIC to "دخول 🚀",
                AppLanguage.FRENCH to "Entrer 🚀"
            ),
            "your_groups" to mapOf(
                AppLanguage.AMARINYA to "የእርስዎ ቡድኖች:",
                AppLanguage.ENGLISH to "Your Groups:",
                AppLanguage.OROMOO to "Garaa Gareewwan Keessan:",
                AppLanguage.TIGRINYA to "ናትኩም ጉጅለታት:",
                AppLanguage.SOMALI to "Kooxahaaga:",
                AppLanguage.GEDEO to "Aki Kutaawwa:",
                AppLanguage.ARABIC to "مجموعاتك:",
                AppLanguage.FRENCH to "Vos Groupes:"
            ),
            "registered_users" to mapOf(
                AppLanguage.AMARINYA to "የተመዘገቡ ተጠቃሚዎች (1-on-1):",
                AppLanguage.ENGLISH to "Registered Users (1-on-1):",
                AppLanguage.OROMOO to "Fayyadamtoota Galmaa'an (1-on-1):",
                AppLanguage.TIGRINYA to "ተመዝገብቲ ተጠቀምቲ (1-on-1):",
                AppLanguage.SOMALI to "Isticmaalayaasha Galsho ah (1-on-1):",
                AppLanguage.GEDEO to "Mane Dagga (1-on-1):",
                AppLanguage.ARABIC to "المستخدمون المسجلون (1-על-1):",
                AppLanguage.FRENCH to "Utilisateurs Enregistrés (1-à-1):"
            ),
            "no_other_users" to mapOf(
                AppLanguage.AMARINYA to "አዲስ ተጠቃሚ ሲመዘገብ ወይም አፑን ለጓደኛዎ ሲልኩለት የስሙ ዝርዝር እዚህ ይወጣል 👋",
                AppLanguage.ENGLISH to "When a new user registers or joins, their name will appear here 👋",
                AppLanguage.OROMOO to "Namni haaraa yeroo galmaa'u maqaan isaanii asitti mul'ata 👋",
                AppLanguage.TIGRINYA to "ሓዱሽ ተጠቃሚ ክምዝገብ ከሎ ስሙ ኣብዚ ክወጽእ እዩ 👋",
                AppLanguage.SOMALI to "Marka isticmaale cusub uu galo magaciisa halkan ayuu ka muuqan doonaa 👋",
                AppLanguage.GEDEO to "Mane daggi manni yero e'e su'me asse fula 👋",
                AppLanguage.ARABIC to "عند تسجيل مستخدم جديد، سيظهر اسمه هنا 👋",
                AppLanguage.FRENCH to "Lorsqu'un nouvel utilisateur s'inscrit, son nom apparaîtra ici 👋"
            ),
            "edit_profile_btn" to mapOf(
                AppLanguage.AMARINYA to "አስተካክል",
                AppLanguage.ENGLISH to "Edit",
                AppLanguage.OROMOO to "Sirreessi",
                AppLanguage.TIGRINYA to "አስተኻኽል",
                AppLanguage.SOMALI to "Wax ka beddel",
                AppLanguage.GEDEO to "Sirressi",
                AppLanguage.ARABIC to "تعديل",
                AppLanguage.FRENCH to "Modifier"
            ),
            "my_profile" to mapOf(
                AppLanguage.AMARINYA to "እኔ (My Profile)",
                AppLanguage.ENGLISH to "My Profile",
                AppLanguage.OROMOO to "Profaayilii Koorra",
                AppLanguage.TIGRINYA to "ፕሮፋይለይ",
                AppLanguage.SOMALI to "Profaayilkayga",
                AppLanguage.GEDEO to "Ani Profile",
                AppLanguage.ARABIC to "ملفي الشخصي",
                AppLanguage.FRENCH to "Mon Profil"
            ),
            "chat_action" to mapOf(
                AppLanguage.AMARINYA to "💬 ቻት",
                AppLanguage.ENGLISH to "💬 Chat",
                AppLanguage.OROMOO to "💬 Haasa'a",
                AppLanguage.TIGRINYA to "💬 ቻት",
                AppLanguage.SOMALI to "💬 Wada sheekaysi",
                AppLanguage.GEDEO to "💬 Chate",
                AppLanguage.ARABIC to "💬 دردشة",
                AppLanguage.FRENCH to "💬 Discuter"
            ),
            "settings" to mapOf(
                AppLanguage.AMARINYA to "ቅንብሮች",
                AppLanguage.ENGLISH to "Settings",
                AppLanguage.OROMOO to "Qindaimoota",
                AppLanguage.TIGRINYA to "ምድላዋት",
                AppLanguage.SOMALI to "Togagga",
                AppLanguage.GEDEO to "Settings",
                AppLanguage.ARABIC to "الإعدادات",
                AppLanguage.FRENCH to "Paramètres"
            ),
            "select_language" to mapOf(
                AppLanguage.AMARINYA to "ቋንቋ ይምረጡ:",
                AppLanguage.ENGLISH to "Select Language:",
                AppLanguage.OROMOO to "Afaan Filadhu:",
                AppLanguage.TIGRINYA to "ቋንቋ ሕረዩ:",
                AppLanguage.SOMALI to "Xidh Lughada:",
                AppLanguage.GEDEO to "Afaane Filadhe:",
                AppLanguage.ARABIC to "اختر اللغة:",
                AppLanguage.FRENCH to "Sélectionnez la Langue:"
            ),
            "select_theme" to mapOf(
                AppLanguage.AMARINYA to "የስክሪን ገጽታ:",
                AppLanguage.ENGLISH to "Theme Mode:",
                AppLanguage.OROMOO to "Akaakuu Moodii:",
                AppLanguage.TIGRINYA to "ዓይነት ገጽታ:",
                AppLanguage.SOMALI to "Habka Mawduuca:",
                AppLanguage.GEDEO to "Theme Mode:",
                AppLanguage.ARABIC to "وضع المظهر:",
                AppLanguage.FRENCH to "Thème d'affichage:"
            ),
            "dark_mode" to mapOf(
                AppLanguage.AMARINYA to "🌙 የሌሊት ብርሃን (Dark Mode)",
                AppLanguage.ENGLISH to "🌙 Dark Mode",
                AppLanguage.OROMOO to "🌙 Moodii Dukkana",
                AppLanguage.TIGRINYA to "🌙 ናይ ጸልማት ገጽታ",
                AppLanguage.SOMALI to "🌙 Habka Madow",
                AppLanguage.GEDEO to "🌙 Dark Mode",
                AppLanguage.ARABIC to "🌙 الوضع الداكن",
                AppLanguage.FRENCH to "🌙 Mode Sombre"
            ),
            "light_mode" to mapOf(
                AppLanguage.AMARINYA to "☀️ የቀን ብርሃን (Light Mode)",
                AppLanguage.ENGLISH to "☀️ Light Mode",
                AppLanguage.OROMOO to "☀️ Moodii Ifa",
                AppLanguage.TIGRINYA to "☀️ ናይ ብርሃን ገጽታ",
                AppLanguage.SOMALI to "☀️ Habka Fudud",
                AppLanguage.GEDEO to "☀️ Light Mode",
                AppLanguage.ARABIC to "☀️ الوضع الفاتح",
                AppLanguage.FRENCH to "☀️ Mode Clair"
            ),
            "system_mode" to mapOf(
                AppLanguage.AMARINYA to "📱 ከስልኩ ጋር የሚስማማ (System)",
                AppLanguage.ENGLISH to "📱 System Default",
                AppLanguage.OROMOO to "📱 Dhaabbata Sirnaa",
                AppLanguage.TIGRINYA to "📱 ናይ ስርዓት ገጽታ",
                AppLanguage.SOMALI to "📱 Ugu Horeeya System-ka",
                AppLanguage.GEDEO to "📱 System Mode",
                AppLanguage.ARABIC to "📱 افتراضي النظام",
                AppLanguage.FRENCH to "📱 Par Défaut"
            ),
            "type_message" to mapOf(
                AppLanguage.AMARINYA to "መልእክት ይጻፉ...",
                AppLanguage.ENGLISH to "Type a message...",
                AppLanguage.OROMOO to "Ergaa barreessi...",
                AppLanguage.TIGRINYA to "መልእኽቲ ጽሓፉ...",
                AppLanguage.SOMALI to "Qor xaqiiqda...",
                AppLanguage.GEDEO to "Chate borressi...",
                AppLanguage.ARABIC to "اكتب رسالة...",
                AppLanguage.FRENCH to "Écrivez un message..."
            ),
            "sign_out" to mapOf(
                AppLanguage.AMARINYA to "ከመለያ ውጣ",
                AppLanguage.ENGLISH to "Sign Out",
                AppLanguage.OROMOO to "Ba'i",
                AppLanguage.TIGRINYA to "ወጽእ",
                AppLanguage.SOMALI to "Ka bax",
                AppLanguage.GEDEO to "Fula",
                AppLanguage.ARABIC to "تسجيل الخروج",
                AppLanguage.FRENCH to "Déconnexion"
            )
        )
    }
}
