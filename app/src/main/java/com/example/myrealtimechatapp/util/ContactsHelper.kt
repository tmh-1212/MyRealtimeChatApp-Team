package com.example.myrealtimechatapp.util

import android.content.Context
import android.provider.ContactsContract

data class DeviceContact(
    val name: String,
    val phoneNumber: String
)

object ContactsHelper {

    fun readDeviceContacts(context: Context): List<DeviceContact> {
        val contactList = mutableListOf<DeviceContact>()
        val contentResolver = context.contentResolver

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        try {
            val cursor = contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )

            cursor?.use {
                val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (it.moveToNext()) {
                    val name = if (nameIndex >= 0) it.getString(nameIndex) ?: "" else ""
                    val number = if (numberIndex >= 0) it.getString(numberIndex) ?: "" else ""

                    if (name.isNotBlank() && number.isNotBlank()) {
                        contactList.add(DeviceContact(name, number))
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return contactList.distinctBy { it.phoneNumber }
    }
}
