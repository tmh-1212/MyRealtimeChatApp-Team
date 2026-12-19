package com.example.myrealtimechatapp.model

data class Country(
    val name: String,
    val dialCode: String,
    val flag: String
)

object GlobalCountries {
    val list = listOf(
        Country("Ethiopia", "+251", "🇪🇹"),
        Country("United States", "+1", "🇺🇸"),
        Country("United Kingdom", "+44", "🇬🇧"),
        Country("Kenya", "+254", "🇰🇪"),
        Country("United Arab Emirates", "+971", "🇦🇪"),
        Country("Saudi Arabia", "+966", "🇸🇦"),
        Country("Sudan", "+249", "🇸🇩"),
        Country("Djibouti", "+253", "🇩🇯"),
        Country("Somalia", "+252", "🇸🇴"),
        Country("Eritrea", "+291", "🇪🇷"),
        Country("Germany", "+49", "🇩🇪"),
        Country("Canada", "+1", "🇨🇦"),
        Country("South Africa", "+27", "🇿🇦"),
        Country("Italy", "+39", "🇮🇹"),
        Country("France", "+33", "🇫🇷"),
        Country("Uganda", "+256", "🇺🇬")
    )
}
