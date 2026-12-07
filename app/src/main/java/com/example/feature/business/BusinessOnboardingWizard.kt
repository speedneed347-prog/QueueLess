package com.example.feature.business

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.AppLanguage
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.location.GeoPointData
import com.example.core.media.FirestoreBase64Image
import com.example.core.media.FirestorePhotoCodec
import com.example.core.media.ShopPhotosEditorSection
import com.example.core.media.SinglePhotoPickerCard
import com.example.data.repository.DraftCatalogEntry
import com.example.data.repository.DraftStaffEntry
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import java.net.URLDecoder
import java.net.URLEncoder

data class BusinessOnboardingDraft(
    val step: Int = 1,
    val name: String = "",
    val category: BusinessCategory = BusinessCategory.SALON,
    val description: String = "",
    val address: String = "",
    val city: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val googleMapsUrl: String? = null,
    val contactPhone: String = "",
    val timezone: String = "Asia/Kolkata",
    val currencyCode: String = "INR",
    val workingDays: List<String> = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT"),
    val openTime: String = "09:00",
    val closeTime: String = "20:00",
    val slotDurationMinutes: Int = 30,
    val capacityPerSlot: Int = 2,
    val paymentInstructions: String = "",
    val enabledFeatures: Set<BusinessFeature> = BusinessCategoryBlueprints.forCategory(BusinessCategory.SALON).recommendedFeatures,
    val customFeatures: List<String> = emptyList(),
    val coverImageBase64: String? = null,
    val galleryImagesBase64: List<String> = emptyList(),
    val items: List<DraftCatalogEntry> = emptyList(),
    val staff: List<DraftStaffEntry> = emptyList()
)

/**
 * Pure-Kotlin lossless serializer for saving/resuming 8-step onboarding drafts
 * in DataStore without adding external serialization plugins.
 */
object OnboardingDraftCodec {
    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
    private fun dec(v: String): String = runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)

    fun encode(draft: BusinessOnboardingDraft): String {
        val pairs = linkedMapOf(
            "step" to draft.step.coerceIn(1, 8).toString(),
            "name" to enc(draft.name),
            "category" to draft.category.name,
            "description" to enc(draft.description),
            "address" to enc(draft.address),
            "city" to enc(draft.city),
            "lat" to (draft.latitude?.toString() ?: ""),
            "lng" to (draft.longitude?.toString() ?: ""),
            "mapsUrl" to enc(draft.googleMapsUrl.orEmpty()),
            "phone" to enc(draft.contactPhone),
            "tz" to enc(draft.timezone),
            "currency" to enc(draft.currencyCode),
            "days" to draft.workingDays.joinToString(","),
            "open" to enc(draft.openTime),
            "close" to enc(draft.closeTime),
            "slotMin" to draft.slotDurationMinutes.toString(),
            "cap" to draft.capacityPerSlot.toString(),
            "pay" to enc(draft.paymentInstructions),
            "features" to draft.enabledFeatures.joinToString(",") { it.name },
            "custom" to draft.customFeatures.joinToString(",") { enc(it) },
            "items" to draft.items.joinToString(";") { item ->
                listOf(
                    enc(item.name),
                    enc(item.description),
                    item.price.toString(),
                    item.offerPrice?.toString() ?: "",
                    item.durationMinutes.toString(),
                    item.stockQuantity?.toString() ?: "",
                    item.capacity?.toString() ?: "",
                    enc(item.unitLabel),
                    enc(item.categoryTag)
                ).joinToString("|")
            },
            "staff" to draft.staff.joinToString(";") { member ->
                listOf(
                    enc(member.name),
                    enc(member.roleTitle),
                    enc(member.specialty),
                    enc(member.phone),
                    enc(member.shiftStart),
                    enc(member.shiftEnd)
                ).joinToString("|")
            }
        )
        return pairs.entries.joinToString("\n") { "${it.key}=${it.value}" }
    }

    fun decode(raw: String?): BusinessOnboardingDraft? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val map = raw.lines()
                .mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
                }.toMap()
            val category = BusinessCategory.fromRaw(map["category"])
            val bp = BusinessCategoryBlueprints.forCategory(category)
            val features = map["features"]
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?.mapNotNull { BusinessFeature.fromRaw(it) }
                ?.toSet()
                ?.takeIf { it.isNotEmpty() }
                ?: bp.recommendedFeatures
            val customFeatures = map["custom"]
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?.map { dec(it) }
                ?: emptyList()
            val items = map["items"]
                ?.split(";")
                ?.filter { it.isNotBlank() }
                ?.mapNotNull { row ->
                    val parts = row.split("|")
                    if (parts.size < 5) null else DraftCatalogEntry(
                        name = dec(parts[0]),
                        description = dec(parts[1]),
                        price = parts[2].toDoubleOrNull() ?: 0.0,
                        offerPrice = parts[3].toDoubleOrNull(),
                        durationMinutes = parts[4].toIntOrNull() ?: 30,
                        stockQuantity = parts.getOrNull(5)?.toIntOrNull(),
                        capacity = parts.getOrNull(6)?.toIntOrNull(),
                        unitLabel = parts.getOrNull(7)?.let(::dec).orEmpty(),
                        categoryTag = parts.getOrNull(8)?.let(::dec).orEmpty()
                    )
                } ?: emptyList()
            val staff = map["staff"]
                ?.split(";")
                ?.filter { it.isNotBlank() }
                ?.mapNotNull { row ->
                    val parts = row.split("|")
                    if (parts.size < 2) null else DraftStaffEntry(
                        name = dec(parts[0]),
                        roleTitle = dec(parts[1]),
                        specialty = parts.getOrNull(2)?.let(::dec).orEmpty(),
                        phone = parts.getOrNull(3)?.let(::dec).orEmpty(),
                        shiftStart = parts.getOrNull(4)?.let(::dec).orEmpty().ifBlank { "09:00" },
                        shiftEnd = parts.getOrNull(5)?.let(::dec).orEmpty().ifBlank { "19:00" }
                    )
                } ?: emptyList()

            BusinessOnboardingDraft(
                step = map["step"]?.toIntOrNull()?.coerceIn(1, 8) ?: 1,
                name = dec(map["name"].orEmpty()),
                category = category,
                description = dec(map["description"].orEmpty()),
                address = dec(map["address"].orEmpty()),
                city = dec(map["city"].orEmpty()),
                latitude = map["lat"]?.toDoubleOrNull(),
                longitude = map["lng"]?.toDoubleOrNull(),
                googleMapsUrl = dec(map["mapsUrl"].orEmpty()).takeIf { it.isNotBlank() },
                contactPhone = dec(map["phone"].orEmpty()),
                timezone = dec(map["tz"].orEmpty()).ifBlank { "Asia/Kolkata" },
                currencyCode = dec(map["currency"].orEmpty()).ifBlank { "INR" },
                workingDays = map["days"]?.split(",")?.filter { it.isNotBlank() }
                    ?.takeIf { it.isNotEmpty() } ?: listOf("MON", "TUE", "WED", "THU", "FRI", "SAT"),
                openTime = dec(map["open"].orEmpty()).ifBlank { "09:00" },
                closeTime = dec(map["close"].orEmpty()).ifBlank { "20:00" },
                slotDurationMinutes = map["slotMin"]?.toIntOrNull() ?: bp.defaultSlotDurationMinutes,
                capacityPerSlot = map["cap"]?.toIntOrNull() ?: bp.defaultCapacityPerSlot,
                paymentInstructions = dec(map["pay"].orEmpty()),
                enabledFeatures = features,
                customFeatures = customFeatures,
                items = items,
                staff = staff
            )
        }.getOrNull()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessOnboardingWizard(
    language: AppLanguage,
    isOnline: Boolean,
    showCancel: Boolean,
    savedDraftJson: String?,
    onSaveDraft: (String) -> Unit,
    onClearDraft: () -> Unit,
    onCancel: () -> Unit,
    onPublish: (BusinessOnboardingDraft) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val parsedDraft = remember(savedDraftJson) { OnboardingDraftCodec.decode(savedDraftJson) }
    var draftPromptDismissed by remember { mutableStateOf(false) }

    var step by remember { mutableIntStateOf(1) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(BusinessCategory.SALON) }
    var description by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var selectedLocation by remember { mutableStateOf<GeoPointData?>(null) }
    var googleMapsUrl by remember { mutableStateOf<String?>(null) }
    var phone by remember { mutableStateOf("") }
    var timezone by remember { mutableStateOf("Asia/Kolkata") }
    var currencyCode by remember { mutableStateOf("INR") }
    var workingDays by remember { mutableStateOf(listOf("MON", "TUE", "WED", "THU", "FRI", "SAT")) }
    var openTime by remember { mutableStateOf("09:00") }
    var closeTime by remember { mutableStateOf("20:00") }
    var slotDurationMinutes by remember { mutableIntStateOf(30) }
    var capacityPerSlot by remember { mutableIntStateOf(2) }
    var paymentInstructions by remember { mutableStateOf("") }
    var featuresCustomized by remember { mutableStateOf(false) }
    var enabledFeatures by remember {
        mutableStateOf(BusinessCategoryBlueprints.forCategory(BusinessCategory.SALON).recommendedFeatures)
    }
    var customFeatures by remember { mutableStateOf<List<String>>(emptyList()) }
    var customFeatureInput by remember { mutableStateOf("") }
    var coverImageBase64 by remember { mutableStateOf<String?>(null) }
    var galleryImagesBase64 by remember { mutableStateOf<List<String>>(emptyList()) }

    var catalogItems by remember { mutableStateOf<List<DraftCatalogEntry>>(emptyList()) }
    var newItemName by remember { mutableStateOf("") }
    var newItemDescription by remember { mutableStateOf("") }
    var newItemImageBase64 by remember { mutableStateOf<String?>(null) }
    var newItemPrice by remember { mutableStateOf("") }
    var newItemOfferPrice by remember { mutableStateOf("") }
    var newItemDuration by remember { mutableStateOf("30") }
    var newItemStock by remember { mutableStateOf("") }
    var newItemUnit by remember { mutableStateOf("") }

    var staffList by remember { mutableStateOf<List<DraftStaffEntry>>(emptyList()) }
    var newStaffName by remember { mutableStateOf("") }
    var newStaffRole by remember { mutableStateOf("") }
    var newStaffSpecialty by remember { mutableStateOf("") }

    val blueprint = remember(category) { BusinessCategoryBlueprints.forCategory(category) }
    val currencySymbol = when (currencyCode) {
        "BDT" -> "৳"
        "USD" -> "$"
        else -> "₹"
    }

    fun buildCurrentDraft(): BusinessOnboardingDraft = BusinessOnboardingDraft(
        step = step,
        name = name,
        category = category,
        description = description,
        address = address,
        city = city,
        latitude = selectedLocation?.latitude,
        longitude = selectedLocation?.longitude,
        googleMapsUrl = googleMapsUrl,
        contactPhone = phone,
        timezone = timezone,
        currencyCode = currencyCode,
        workingDays = workingDays,
        openTime = openTime,
        closeTime = closeTime,
        slotDurationMinutes = slotDurationMinutes,
        capacityPerSlot = capacityPerSlot,
        paymentInstructions = paymentInstructions,
        enabledFeatures = enabledFeatures,
        customFeatures = customFeatures,
        coverImageBase64 = coverImageBase64,
        galleryImagesBase64 = galleryImagesBase64,
        items = catalogItems,
        staff = staffList
    )

    fun applyDraft(d: BusinessOnboardingDraft) {
        step = d.step
        name = d.name
        category = d.category
        description = d.description
        address = d.address
        city = d.city
        selectedLocation = if (d.latitude != null && d.longitude != null) GeoPointData(d.latitude, d.longitude) else null
        googleMapsUrl = d.googleMapsUrl
        phone = d.contactPhone
        timezone = d.timezone
        currencyCode = d.currencyCode
        workingDays = d.workingDays
        openTime = d.openTime
        closeTime = d.closeTime
        slotDurationMinutes = d.slotDurationMinutes
        capacityPerSlot = d.capacityPerSlot
        paymentInstructions = d.paymentInstructions
        enabledFeatures = d.enabledFeatures
        featuresCustomized = true
        customFeatures = d.customFeatures
        coverImageBase64 = d.coverImageBase64
        galleryImagesBase64 = d.galleryImagesBase64
        catalogItems = d.items
        staffList = d.staff
        draftPromptDismissed = true
    }

    val stepTitles = listOf(
        if (isBn) "ধাপ ১: ব্যবসার নাম ও ধরন" else "Step 1: Business Name & Category",
        if (isBn) "ধাপ ২: ঠিকানা, যোগাযোগ ও ম্যাপ পিন" else "Step 2: Address, Contact & Map Pin",
        if (isBn) "ধাপ ৩: কর্মদিবস ও সময়সূচি" else "Step 3: Working Days & Hours",
        if (isBn) "ধাপ ৪: ব্যবসার ফিচার নির্বাচন" else "Step 4: Choose Your Features",
        if (isBn) "ধাপ ৫: ${blueprint.catalogTitleBn} যোগ করুন" else "Step 5: Add ${blueprint.catalogTitleEn}",
        if (isBn) "ধাপ ৬: ${blueprint.staffTitleBn} (ঐচ্ছিক)" else "Step 6: Add ${blueprint.staffTitleEn} (Optional)",
        if (isBn) "ধাপ ৭: প্রোফাইল প্রিভিউ" else "Step 7: Preview Business Profile",
        if (isBn) "ধাপ ৮: প্রকাশ করুন" else "Step 8: Publish Business Profile"
    )

    val canAdvanceFromCurrentStep = when (step) {
        1 -> name.trim().length >= 2
        2 -> address.trim().length >= 3 && city.trim().length >= 2
        3 -> workingDays.isNotEmpty() && openTime.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) &&
            closeTime.matches(Regex("^[0-2][0-9]:[0-5][0-9]$"))
        4 -> enabledFeatures.isNotEmpty()
        else -> true
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("business_registration_form")
    ) {
        if (parsedDraft != null && !draftPromptDismissed) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (isBn) "অসমাপ্ত রেজিস্ট্রেশন পাওয়া গেছে" else "Saved Registration Progress Found",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${parsedDraft.name.ifBlank { "Untitled Business" }} • Step ${parsedDraft.step} of 8",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { applyDraft(parsedDraft) },
                                modifier = Modifier.testTag("resume_draft_button")
                            ) { Text(if (isBn) "আগের জায়গা থেকে শুরু করুন" else "Resume Draft") }
                            OutlinedButton(onClick = {
                                onClearDraft()
                                draftPromptDismissed = true
                            }) { Text(if (isBn) "নতুন করে শুরু" else "Discard") }
                        }
                    }
                }
            }
        }

        // Header + progress
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stepTitles[step - 1],
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill("$step / 8", StatusTone.INFO)
                }
                LinearProgressIndicator(
                    progress = { step / 8f },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onSaveDraft(OnboardingDraftCodec.encode(buildCurrentDraft())) },
                        modifier = Modifier.testTag("save_draft_button")
                    ) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "সেভ করে পরে সম্পন্ন করুন" else "Save & Finish Later")
                    }
                    if (showCancel) {
                        TextButton(onClick = onCancel) {
                            Text(if (isBn) "বাতিল" else "Cancel")
                        }
                    }
                }
            }
        }

        when (step) {
            1 -> {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isBn) "ব্যবসার নাম *" else "Business Name *") },
                        placeholder = { Text("e.g. Royal Cuts Salon, Sunrise Clinic") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("biz_name_input")
                    )
                }
                item {
                    Text(
                        text = if (isBn) "ব্যবসার ধরন নির্বাচন করুন *" else "Select Business Category *",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BusinessCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = {
                                    category = cat
                                    val bp = BusinessCategoryBlueprints.forCategory(cat)
                                    slotDurationMinutes = bp.defaultSlotDurationMinutes
                                    capacityPerSlot = bp.defaultCapacityPerSlot
                                    if (!featuresCustomized) {
                                        enabledFeatures = bp.recommendedFeatures
                                    }
                                },
                                label = { Text(if (isBn) cat.bengaliName else cat.displayName) },
                                modifier = Modifier.testTag("wizard_cat_${cat.name}")
                            )
                        }
                    }
                }
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isBn) "স্মার্ট সেটআপ গাইড" else "Smart Setup Tip",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isBn) blueprint.setupTipBn else blueprint.setupTipEn,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(if (isBn) "সংক্ষিপ্ত বিবরণ (ঐচ্ছিক)" else "Short Description (Optional)") },
                        placeholder = { Text("Tell customers what makes your business special") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    ShopPhotosEditorSection(
                        coverPhotoBase64 = coverImageBase64,
                        galleryPhotosBase64 = galleryImagesBase64,
                        isBn = isBn,
                        isOnline = isOnline,
                        showSaveButton = false,
                        onCoverPhotoChanged = { coverImageBase64 = it },
                        onGalleryPhotosChanged = { galleryImagesBase64 = it }
                    )
                }
            }

            2 -> {
                item {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text(if (isBn) "সম্পূর্ণ ঠিকানা *" else "Street Address *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("biz_address_input")
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text(if (isBn) "শহর *" else "City *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("biz_city_input")
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(if (isBn) "ফোন নম্বর" else "Contact Phone") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = timezone,
                            onValueChange = { timezone = it },
                            label = { Text("Timezone") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isBn) "মুদ্রা" else "Currency", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("INR" to "₹", "BDT" to "৳", "USD" to "$").forEach { (code, sym) ->
                                    FilterChip(
                                        selected = currencyCode == code,
                                        onClick = { currencyCode = code },
                                        label = { Text("$code $sym") }
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    val query = listOf(name, address, city).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                    BusinessLocationPickerCard(
                        selectedLocation = selectedLocation,
                        googleMapsUrl = googleMapsUrl,
                        addressQuery = query,
                        isOnline = isOnline,
                        onLocationSelected = { point, url ->
                            selectedLocation = point
                            googleMapsUrl = url
                        },
                        onReverseGeocoded = { resolved ->
                            if (address.isBlank() && !resolved.streetAddress.isNullOrBlank()) address = resolved.streetAddress
                            if (city.isBlank() && !resolved.city.isNullOrBlank()) city = resolved.city
                        }
                    )
                }
            }

            3 -> {
                item {
                    Text(
                        text = if (isBn) "খোলা থাকার দিন *" else "Working Days *",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BusinessCategoryBlueprints.allWeekDays.forEach { day ->
                            val selected = workingDays.contains(day)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    workingDays = if (selected) workingDays - day else workingDays + day
                                },
                                label = { Text(day) }
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = openTime,
                            onValueChange = { openTime = it.take(5) },
                            label = { Text(if (isBn) "খোলার সময় (HH:mm)" else "Open Time (HH:mm)") },
                            placeholder = { Text("09:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = closeTime,
                            onValueChange = { closeTime = it.take(5) },
                            label = { Text(if (isBn) "বন্ধের সময় (HH:mm)" else "Close Time (HH:mm)") },
                            placeholder = { Text("20:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = paymentInstructions,
                        onValueChange = { paymentInstructions = it },
                        label = { Text(if (isBn) "পেমেন্ট নির্দেশনা (ঐচ্ছিক)" else "Accepted Payment Methods (Optional)") },
                        placeholder = { Text("e.g. Cash / UPI / bKash / Card") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            4 -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBn) "আপনার ব্যবসার প্রয়োজনীয় ফিচার চালু রাখুন" else "Choose what details to display on your shop page",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            enabledFeatures = blueprint.recommendedFeatures
                            featuresCustomized = false
                        }) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Recommended")
                        }
                    }
                }
                val directoryFeatures = BusinessFeature.entries.filter {
                    it != BusinessFeature.BOOKING && it != BusinessFeature.QUEUE
                }
                items(directoryFeatures, key = { it.name }) { feature ->
                    val checked = enabledFeatures.contains(feature)
                    val isRecommended = blueprint.recommendedFeatures.contains(feature)
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (isBn) feature.bengaliName else feature.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (isRecommended) {
                                        StatusPill("Recommended", StatusTone.OPEN)
                                    }
                                }
                                Text(feature.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = checked,
                                onCheckedChange = { on ->
                                    featuresCustomized = true
                                    enabledFeatures = if (on) enabledFeatures + feature else enabledFeatures - feature
                                },
                                modifier = Modifier.testTag("wizard_feature_${feature.name}")
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = if (isBn) "কাস্টম ফিচার যোগ করুন (ঐচ্ছিক)" else "Custom Business Features (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = customFeatureInput,
                            onValueChange = { customFeatureInput = it.take(40) },
                            label = { Text("e.g. Home Visit, Free Wi-Fi, Emergency Care") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val clean = customFeatureInput.trim()
                                if (clean.length >= 2 && !customFeatures.contains(clean) && customFeatures.size < 12) {
                                    customFeatures = customFeatures + clean
                                    customFeatureInput = ""
                                }
                            },
                            enabled = customFeatureInput.trim().length >= 2
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add custom feature")
                        }
                    }
                    if (customFeatures.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            customFeatures.forEach { cf ->
                                InputChip(
                                    selected = true,
                                    onClick = { customFeatures = customFeatures - cf },
                                    label = { Text(cf) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            5 -> {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Add ${blueprint.itemSingularEn}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Examples: ${blueprint.examplePlaceholderEn}. You can also skip and add more anytime from your dashboard.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = newItemName,
                                onValueChange = { newItemName = it },
                                label = { Text("${blueprint.itemSingularEn} Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("wizard_item_name")
                            )
                            OutlinedTextField(
                                value = newItemDescription,
                                onValueChange = { newItemDescription = it.take(300) },
                                label = { Text(if (isBn) "বিবরণ (ঐচ্ছিক)" else "Description (Optional)") },
                                placeholder = {
                                    Text(
                                        if (isBn) "যেমন: খাবারের উপকরণ বা হেয়ারকাট স্টাইলের বিবরণ লিখুন"
                                        else "e.g. Describe ingredients, haircut style, or what's included"
                                    )
                                },
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SinglePhotoPickerCard(
                                title = if (isBn) "${blueprint.itemSingularBn}-এর ফটো (ঐচ্ছিক)" else "${blueprint.itemSingularEn} Photo (Optional)",
                                subtitle = if (isBn) "ছবির পাশে বিবরণসহ গ্রাহকদের দেখানো হবে" else "Shown beside description so customers can preview before visiting",
                                photoBase64 = newItemImageBase64,
                                isBn = isBn,
                                maxDimensionPx = 480,
                                maxBase64Chars = FirestorePhotoCodec.MAX_SERVICE_BASE64_CHARS,
                                aspectRatio = 4f / 3f,
                                testTagPrefix = "wizard_item_photo",
                                onPhotoChanged = { newItemImageBase64 = it }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newItemPrice,
                                    onValueChange = { newItemPrice = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Price ($currencySymbol)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (blueprint.supportsOffers) {
                                    OutlinedTextField(
                                        value = newItemOfferPrice,
                                        onValueChange = { newItemOfferPrice = it.filter { c -> c.isDigit() || c == '.' } },
                                        label = { Text("Offer ($currencySymbol)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newItemDuration,
                                    onValueChange = { newItemDuration = it.filter(Char::isDigit) },
                                    label = { Text("Duration (min)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (blueprint.supportsStock || blueprint.supportsCapacityPerItem) {
                                    OutlinedTextField(
                                        value = newItemStock,
                                        onValueChange = { newItemStock = it.filter(Char::isDigit) },
                                        label = { Text(if (blueprint.supportsStock) "Stock / Qty" else "Capacity") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = newItemUnit,
                                        onValueChange = { newItemUnit = it },
                                        label = { Text("Unit (${blueprint.unitHint})") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    val clean = newItemName.trim()
                                    if (clean.length >= 2) {
                                        val entry = DraftCatalogEntry(
                                            name = clean,
                                            description = newItemDescription.trim(),
                                            price = newItemPrice.toDoubleOrNull() ?: 0.0,
                                            offerPrice = newItemOfferPrice.toDoubleOrNull(),
                                            durationMinutes = (newItemDuration.toIntOrNull() ?: blueprint.defaultSlotDurationMinutes).coerceIn(5, 240),
                                            stockQuantity = if (blueprint.supportsStock) newItemStock.toIntOrNull() else null,
                                            capacity = if (blueprint.supportsCapacityPerItem) newItemStock.toIntOrNull() else null,
                                            unitLabel = newItemUnit.trim().ifBlank { blueprint.unitHint },
                                            imageBase64 = newItemImageBase64
                                        )
                                        catalogItems = catalogItems + entry
                                        newItemName = ""
                                        newItemDescription = ""
                                        newItemImageBase64 = null
                                        newItemPrice = ""
                                        newItemOfferPrice = ""
                                        newItemStock = ""
                                        newItemUnit = ""
                                    }
                                },
                                enabled = newItemName.trim().length >= 2,
                                modifier = Modifier.fillMaxWidth().testTag("wizard_add_item_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add to ${blueprint.catalogTitleEn}")
                            }
                        }
                    }
                }
                if (catalogItems.isNotEmpty()) {
                    item {
                        Text("Added (${catalogItems.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    itemsIndexed(catalogItems) { idx, item ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!item.imageBase64.isNullOrBlank()) {
                                    FirestoreBase64Image(
                                        base64 = item.imageBase64,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (item.description.isNotBlank()) {
                                        Text(
                                            item.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                    Text(
                                        "$currencySymbol${item.offerPrice ?: item.price} • ${item.durationMinutes} min" +
                                            (item.stockQuantity?.let { " • Stock: $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { catalogItems = catalogItems.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove item")
                                }
                            }
                        }
                    }
                }
            }

            6 -> {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Add ${blueprint.staffTitleEn} (Optional)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Customers can pick their preferred staff member when booking. Skip if you work solo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = newStaffName,
                                onValueChange = { newStaffName = it },
                                label = { Text("Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newStaffRole,
                                    onValueChange = { newStaffRole = it },
                                    label = { Text("Role") },
                                    placeholder = { Text(blueprint.staffRoleDefault) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = newStaffSpecialty,
                                    onValueChange = { newStaffSpecialty = it },
                                    label = { Text("Specialty (Optional)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    val clean = newStaffName.trim()
                                    if (clean.length >= 2) {
                                        staffList = staffList + DraftStaffEntry(
                                            name = clean,
                                            roleTitle = newStaffRole.trim().ifBlank { blueprint.staffRoleDefault },
                                            specialty = newStaffSpecialty.trim(),
                                            shiftStart = openTime,
                                            shiftEnd = closeTime
                                        )
                                        newStaffName = ""
                                        newStaffRole = ""
                                        newStaffSpecialty = ""
                                    }
                                },
                                enabled = newStaffName.trim().length >= 2,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Team Member")
                            }
                        }
                    }
                }
                if (staffList.isNotEmpty()) {
                    itemsIndexed(staffList) { idx, member ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${member.roleTitle}${if (member.specialty.isNotBlank()) " • ${member.specialty}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { staffList = staffList.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove staff")
                                }
                            }
                        }
                    }
                }
            }

            7 -> {
                item {
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!coverImageBase64.isNullOrBlank()) {
                                FirestoreBase64Image(
                                    base64 = coverImageBase64,
                                    contentDescription = name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                            StatusPill(if (isBn) category.bengaliName else category.displayName, StatusTone.INFO)
                            Text(name.ifBlank { "(Business Name Missing)" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            if (description.isNotBlank()) {
                                Text(description, style = MaterialTheme.typography.bodyMedium)
                            }
                            HorizontalDivider()
                            Text("Address: $address, $city", style = MaterialTheme.typography.bodyMedium)
                            if (phone.isNotBlank()) Text("Phone: $phone", style = MaterialTheme.typography.bodyMedium)
                            Text("Hours: ${workingDays.joinToString(", ")} • $openTime - $closeTime ($timezone)", style = MaterialTheme.typography.bodyMedium)
                            val shopPhotoCount = (if (!coverImageBase64.isNullOrBlank()) 1 else 0) + galleryImagesBase64.size
                            Text(
                                text = if (isBn) "দোকানের ফটো: $shopPhotoCount টি" else "Shop Photos: $shopPhotoCount uploaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (selectedLocation != null) "Google Maps Pin: Set (Customers get nearest sort & 1-tap directions)" else "Google Maps Pin: Not set yet (you can add later in Profile)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selectedLocation != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider()
                            Text("Enabled Sections (${enabledFeatures.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                enabledFeatures.forEach { f ->
                                    StatusPill(if (isBn) f.bengaliName else f.displayName, StatusTone.OPEN)
                                }
                                customFeatures.forEach { cf ->
                                    StatusPill(cf, StatusTone.NEUTRAL)
                                }
                            }
                            HorizontalDivider()
                            Text("${blueprint.catalogTitleEn}: ${catalogItems.size} item(s) • ${blueprint.staffTitleEn}: ${staffList.size} member(s)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            8 -> {
                item {
                    val isValid = name.trim().length >= 2 && address.trim().length >= 3 && city.trim().length >= 2 && workingDays.isNotEmpty()
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (isBn) "আপনার ব্যবসা প্রকাশের জন্য প্রস্তুত!" else "Ready to Publish Your Business!",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isBn) {
                                    "প্রকাশ করার পরেই আপনার ড্যাশবোর্ড চালু হবে এবং সুপার অ্যাডমিন যাচাইয়ের পর কাছের গ্রাহকরা আপনার দোকান খোলা আছে কিনা, সব সেবা ও কর্মীদের তথ্য দেখতে পাবেন।"
                                } else {
                                    "Your Business Dashboard activates immediately. Once verified, nearby customers can see if you are open right now, view your services and team members, and navigate straight to your shop."
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (!isValid) {
                                Text(
                                    text = "Please complete Name (Step 1), Address & City (Step 2), and Working Days (Step 3) before publishing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = { onPublish(buildCurrentDraft()) },
                                enabled = isOnline && isValid,
                                modifier = Modifier.fillMaxWidth().testTag("publish_business_button")
                            ) {
                                Icon(Icons.Rounded.Publish, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isBn) "ব্যবসা প্রকাশ করুন" else "Publish Business Profile")
                            }
                        }
                    }
                }
            }
        }

        // Bottom wizard navigation controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 1) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.weight(1f).testTag("wizard_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "পিছনে" else "Back")
                    }
                }
                if (step < 8) {
                    Button(
                        onClick = { step += 1 },
                        enabled = canAdvanceFromCurrentStep,
                        modifier = Modifier.weight(1f).testTag("wizard_next_button")
                    ) {
                        Text(if (isBn) "পরবর্তী" else "Next")
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
