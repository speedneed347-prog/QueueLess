package com.example.core.common

import androidx.compose.runtime.staticCompositionLocalOf

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val isPermissionDenied: Boolean = false) : UiState<Nothing>
}

enum class AppLanguage(val code: String, val nativeLabel: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class ThemePreference(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemePreference =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
    }
}

data class AppStrings(
    val appName: String,
    val tagline: String,
    val freeTokenGuarantee: String,
    val offlineBanner: String,
    val continueWithGoogle: String,
    val getStarted: String,
    val skip: String,
    val next: String,
    val navHome: String,
    val navMyTokens: String,
    val navDiscover: String,
    val navNotifications: String,
    val navProfile: String,
    val navBizDashboard: String,
    val navBizQueue: String,
    val navBizServices: String,
    val navBizStaff: String,
    val navBizReports: String,
    val navBizSettings: String,
    val roleCustomer: String,
    val roleBusinessOwner: String,
    val roleStaff: String,
    val roleSuperAdmin: String,
    val slide1Title: String,
    val slide1Body: String,
    val slide2Title: String,
    val slide2Body: String,
    val slide3Title: String,
    val slide3Body: String,
    val searchPlaceholder: String,
    val noBusinessesYetTitle: String,
    val noBusinessesYetBody: String,
    val noTokensYetTitle: String,
    val noTokensYetBody: String,
    val noNotificationsTitle: String,
    val noNotificationsBody: String,
    val registerBusinessCta: String,
    val switchWorkspace: String,
    val signOut: String,
    val deleteAccount: String,
    val languageLabel: String,
    val appearanceLabel: String,
    val dynamicColorLabel: String,
    val privacyPolicyLabel: String,
    val approximateWaitDisclaimer: String
)

private val EnglishStrings = AppStrings(
    appName = "QueueLess",
    tagline = "Smart Digital Queue Management",
    freeTokenGuarantee = "100% Free Customer Tokens",
    offlineBanner = "Offline mode — showing cached records. Live booking requires internet.",
    continueWithGoogle = "Continue with Google",
    getStarted = "Get Started",
    skip = "Skip",
    next = "Next",
    navHome = "Home",
    navMyTokens = "My Tokens",
    navDiscover = "Discover",
    navNotifications = "Alerts",
    navProfile = "Profile",
    navBizDashboard = "Dashboard",
    navBizQueue = "Queue",
    navBizServices = "Services",
    navBizStaff = "Staff",
    navBizReports = "Reports",
    navBizSettings = "Settings",
    roleCustomer = "Customer",
    roleBusinessOwner = "Business Owner",
    roleStaff = "Staff",
    roleSuperAdmin = "Super Admin",
    slide1Title = "Skip the crowded waiting room",
    slide1Body = "Book free digital tokens at verified hospitals, clinics, banks, salons, and public centres.",
    slide2Title = "Live queue tracking & honest ETAs",
    slide2Body = "Watch real-time counter progress with approximate wait estimates derived from actual service durations.",
    slide3Title = "Role-based control for institutions",
    slide3Body = "Verified owners, assigned counter staff, and platform admins operate securely in one unified app.",
    searchPlaceholder = "Search verified businesses, services, or city...",
    noBusinessesYetTitle = "No verified businesses yet",
    noBusinessesYetBody = "Verified hospitals, clinics, banks, and service centres will appear here once approved.",
    noTokensYetTitle = "No active tokens",
    noTokensYetBody = "Your free digital queue tokens and booking history will appear here once you join a live queue.",
    noNotificationsTitle = "You're all caught up",
    noNotificationsBody = "Real-time alerts for token calls, queue pauses, and booking confirmations will appear here.",
    registerBusinessCta = "Register Your Business",
    switchWorkspace = "Switch Workspace",
    signOut = "Sign Out",
    deleteAccount = "Delete Account & Data",
    languageLabel = "Language / ভাষা",
    appearanceLabel = "Theme",
    dynamicColorLabel = "Dynamic Material You Color",
    privacyPolicyLabel = "Privacy & Data Protection",
    approximateWaitDisclaimer = "Estimated wait time is approximate and not guaranteed."
)

private val BengaliStrings = AppStrings(
    appName = "QueueLess",
    tagline = "স্মার্ট ডিজিটাল কিউ ম্যানেজমেন্ট",
    freeTokenGuarantee = "গ্রাহকদের জন্য ১০০% ফ্রি টোকেন",
    offlineBanner = "অফলাইন মোড — সংরক্ষিত তথ্য দেখা যাচ্ছে। লাইভ বুকিংয়ের জন্য ইন্টারনেট প্রয়োজন।",
    continueWithGoogle = "Google দিয়ে চালিয়ে যান",
    getStarted = "শুরু করুন",
    skip = "এড়িয়ে যান",
    next = "পরবর্তী",
    navHome = "হোম",
    navMyTokens = "আমার টোকেন",
    navDiscover = "খুঁজুন",
    navNotifications = "বিজ্ঞপ্তি",
    navProfile = "প্রোফাইল",
    navBizDashboard = "ড্যাশবোর্ড",
    navBizQueue = "কিউ",
    navBizServices = "সেবা",
    navBizStaff = "কর্মী",
    navBizReports = "রিপোর্ট",
    navBizSettings = "সেটিংস",
    roleCustomer = "গ্রাহক",
    roleBusinessOwner = "প্রতিষ্ঠান মালিক",
    roleStaff = "কর্মী",
    roleSuperAdmin = "সুপার অ্যাডমিন",
    slide1Title = "ভিড়ভাট্টা ছাড়াই সিরিয়াল নিন",
    slide1Body = "যাচাইকৃত হাসপাতাল, ক্লিনিক, ব্যাংক, সেলুন ও সেবা কেন্দ্রে বিনামূল্যে ডিজিটাল টোকেন নিন।",
    slide2Title = "লাইভ কিউ ট্র্যাকিং ও আনুমানিক সময়",
    slide2Body = "প্রকৃত সেবার সময়ের ভিত্তিতে রিয়েল-টাইম কাউন্টার আপডেট ও সম্ভাব্য অপেক্ষার সময় জানুন।",
    slide3Title = "প্রতিষ্ঠানের জন্য নিরাপদ রোল নিয়ন্ত্রণ",
    slide3Body = "যাচাইকৃত মালিক, কাউন্টার কর্মী এবং অ্যাডমিনরা এক অ্যাপে নিরাপদে কাজ করুন।",
    searchPlaceholder = "যাচাইকৃত প্রতিষ্ঠান, সেবা বা শহর খুঁজুন...",
    noBusinessesYetTitle = "এখনও কোনো যাচাইকৃত প্রতিষ্ঠান নেই",
    noBusinessesYetBody = "যাচাইকৃত হাসপাতাল, ক্লিনিক, ব্যাংক ও সেবা কেন্দ্র অনুমোদিত হলে এখানে দেখা যাবে।",
    noTokensYetTitle = "কোনো সক্রিয় টোকেন নেই",
    noTokensYetBody = "কোনো লাইভ কিউতে যুক্ত হলে আপনার ফ্রি ডিজিটাল টোকেন ও ইতিহাস এখানে দেখা যাবে।",
    noNotificationsTitle = "কোনো নতুন বিজ্ঞপ্তি নেই",
    noNotificationsBody = "টোকেন কল, কিউ বিরতি এবং বুকিং নিশ্চিতকরণের রিয়েল-টাইম বার্তা এখানে আসবে।",
    registerBusinessCta = "আপনার প্রতিষ্ঠান নিবন্ধন করুন",
    switchWorkspace = "ওয়ার্কস্পেস পরিবর্তন",
    signOut = "সাইন আউট",
    deleteAccount = "অ্যাকাউন্ট ও ডেটা মুছুন",
    languageLabel = "ভাষা / Language",
    appearanceLabel = "থিম",
    dynamicColorLabel = "ডায়নামিক কালার",
    privacyPolicyLabel = "গোপনীয়তা ও ডেটা সুরক্ষা",
    approximateWaitDisclaimer = "অপেক্ষার সময় আনুমানিক, নিশ্চিত নয়।"
)

fun stringsForLanguage(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.BENGALI -> BengaliStrings
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
