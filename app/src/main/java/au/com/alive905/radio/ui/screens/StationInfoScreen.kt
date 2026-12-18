package au.com.alive905.radio.ui.screens

import android.annotation.SuppressLint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicVideo
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.com.alive905.radio.R
import au.com.alive905.radio.data.RadioEndpoints
import au.com.alive905.radio.data.SocialLinkItem
import au.com.alive905.radio.data.SocialPlatform
import au.com.alive905.radio.data.SponsorItem
import au.com.alive905.radio.ui.theme.AliveBrandColors
import au.com.alive905.radio.ui.theme.AliveCyan
import au.com.alive905.radio.ui.theme.AliveLime
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import coil.compose.AsyncImage
import java.io.File
import java.util.Locale

@Composable
internal fun IosStationInfoTab(
    socialLinks: List<SocialLinkItem>,
    sponsors: List<SponsorItem>,
    isLoadingSponsors: Boolean,
    currentShowName: String? = null
) {
    val adaptive = LocalAdaptiveLayout.current
    val contentMaxWidth = if (adaptive.isLandscape) 740.dp else 620.dp

    if (adaptive.useTwoPaneInfo) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = adaptive.screenPaddingH),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = adaptive.screenPaddingV),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
            ) {
                item(key = "station_profile") { StationProfileCard() }
                if (socialLinks.isNotEmpty()) {
                    item(key = "social_media") { SocialMediaSection(socialLinks = socialLinks) }
                }
                item(key = "acknowledgement") { AcknowledgementCard() }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = adaptive.screenPaddingV),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
            ) {
                item(key = "studio_contact") { StudioContactSection(currentShowName = currentShowName) }
                if (sponsors.isNotEmpty() || isLoadingSponsors) {
                    item(key = "our_sponsors") {
                        OurSponsorsSection(
                            sponsors = sponsors,
                            isLoading = isLoadingSponsors
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = adaptive.screenPaddingH,
                vertical = adaptive.screenPaddingV
            ),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
        ) {
            item(key = "station_profile") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    StationProfileCard(modifier = Modifier.widthIn(max = contentMaxWidth))
                }
            }
            item(key = "studio_contact") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    StudioContactSection(currentShowName = currentShowName, modifier = Modifier.widthIn(max = contentMaxWidth))
                }
            }
            if (socialLinks.isNotEmpty()) {
                item(key = "social_media") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SocialMediaSection(
                            socialLinks = socialLinks,
                            modifier = Modifier.widthIn(max = contentMaxWidth),
                            columns = if (adaptive.isLandscape && adaptive.windowWidth >= 600.dp) 3 else 2
                        )
                    }
                }
            }
            if (sponsors.isNotEmpty() || isLoadingSponsors) {
                item(key = "our_sponsors") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        OurSponsorsSection(
                            sponsors = sponsors,
                            isLoading = isLoadingSponsors,
                            modifier = Modifier.widthIn(max = contentMaxWidth),
                            columns = if (adaptive.isLandscape && adaptive.windowWidth >= 600.dp) 3 else 2
                        )
                    }
                }
            }
            item(key = "acknowledgement") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AcknowledgementCard(modifier = Modifier.widthIn(max = contentMaxWidth))
                }
            }
        }
    }
}

@Composable
private fun SocialMediaSection(
    socialLinks: List<SocialLinkItem>,
    modifier: Modifier = Modifier,
    columns: Int = 2
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val colCount = columns.coerceIn(2, 3)

    Column(modifier = modifier.fillMaxWidth()) {
        IosSectionHeader("Social Media")
        IosGroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                socialLinks.chunked(colCount).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            val socialStyle = when (item.platform) {
                                SocialPlatform.FACEBOOK -> Color(0xFF1877F2) to Icons.Rounded.Groups
                                SocialPlatform.INSTAGRAM -> Color(0xFFE1306C) to Icons.Rounded.PhotoCamera
                                SocialPlatform.YOUTUBE -> Color(0xFFFF0000) to Icons.Rounded.PlayCircleFilled
                                SocialPlatform.TIKTOK -> Color(0xFF111111) to Icons.Rounded.MusicVideo
                                SocialPlatform.LINKEDIN -> Color(0xFF0A66C2) to Icons.Rounded.Work
                                SocialPlatform.TWITTER_X -> Color(0xFF1DA1F2) to Icons.Rounded.Tag
                            }
                            val brandColor = socialStyle.first
                            val icon = socialStyle.second
                            Surface(
                                onClick = { openUrl(context, item.url) },
                                shape = RoundedCornerShape(12.dp),
                                color = ios.groupedBackground,
                                border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (item.platform == SocialPlatform.TIKTOK && ios.isDark) {
                                                    Color(0xFF2C2C2E)
                                                } else {
                                                    brandColor
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = item.label,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = item.label,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ios.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        repeat(colCount - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private enum class SponsorLogoShape(
    val tileAspectRatio: Float,
    val innerPadding: Dp
) {
    // Wide horizontal wordmarks & banner logos (aspect >= 2.05)
    WIDE(tileAspectRatio = 2.45f, innerPadding = 9.dp),
    // Standard landscape rectangular logos (1.25 <= aspect < 2.05)
    RECTANGULAR(tileAspectRatio = 1.65f, innerPadding = 10.dp),
    // Square, circular, shield & tall emblem logos (aspect < 1.25)
    SQUARE(tileAspectRatio = 1.0f, innerPadding = 10.dp)
}

private fun classifySponsorLogoShape(aspectRatio: Float?): SponsorLogoShape = when {
    aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f -> SponsorLogoShape.RECTANGULAR
    aspectRatio >= 2.05f -> SponsorLogoShape.WIDE
    aspectRatio >= 1.25f -> SponsorLogoShape.RECTANGULAR
    else -> SponsorLogoShape.SQUARE
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun OurSponsorsSection(
    sponsors: List<SponsorItem>,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    columns: Int = 2
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val resolveAspectRatio = LocalImageAspectRatioResolver.current
    val baseCols = columns.coerceIn(2, 3)

    val photoSponsors = remember(sponsors) {
        sponsors.filter { !it.logoUrl.isNullOrBlank() }
    }

    // Live measured ratios from Coil decode callbacks complement cached file bounds & WP API metadata
    val measuredRatios = remember { mutableStateMapOf<String, Float>() }

    if (!isLoading && photoSponsors.isEmpty()) return

    // Group sponsors by their logo shape (Wide -> Rectangular -> Square) and sort smoothly
    // by aspect ratio descending within each group for visual continuity
    val groupedByShape = remember(photoSponsors, resolveAspectRatio, measuredRatios.toMap()) {
        val withRatios = photoSponsors.map { sponsor ->
            val url = sponsor.logoUrl
            val ratio = (url?.let { measuredRatios[it] ?: resolveAspectRatio(it) } ?: sponsor.logoAspectRatio)
                ?.takeIf { it.isFinite() && it > 0.1f && it < 20f }
            val shape = classifySponsorLogoShape(ratio)
            Triple(sponsor, shape, ratio ?: shape.tileAspectRatio)
        }
        listOf(
            SponsorLogoShape.WIDE,
            SponsorLogoShape.RECTANGULAR,
            SponsorLogoShape.SQUARE
        ).mapNotNull { shape ->
            val items = withRatios
                .filter { it.second == shape }
                .sortedWith(
                    compareByDescending<Triple<SponsorItem, SponsorLogoShape, Float>> { it.third }
                        .thenBy { it.first.name.lowercase(Locale.ENGLISH) }
                )
                .map { it.first }
            if (items.isNotEmpty()) shape to items else null
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IosSectionHeader(
                title = "Our Sponsors",
                modifier = Modifier.weight(1f)
            )
            if (isLoading && photoSponsors.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp, bottom = 8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = ios.accentTint
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Loading…",
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = ios.labelSecondary
                    )
                }
            }
        }

        IosGroupedCard {
            if (isLoading && photoSponsors.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ios.accentTint
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Loading sponsor logos…",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = ios.labelSecondary
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    val containerWidth = this.maxWidth
                    val gridGap = 10.dp

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        var runningColorIndex = 0
                        groupedByShape.forEachIndexed { groupIdx, shapeGroup ->
                            val shape = shapeGroup.first
                            val groupSponsors = shapeGroup.second
                            val groupCols = when (shape) {
                                SponsorLogoShape.WIDE -> if (containerWidth >= 640.dp) 3 else 2
                                SponsorLogoShape.RECTANGULAR -> baseCols
                                SponsorLogoShape.SQUARE -> (baseCols + 1).coerceIn(3, 4)
                            }
                            val tileWidth = ((containerWidth - gridGap * (groupCols - 1)) / groupCols)
                                .coerceAtLeast(64.dp)

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(gridGap)
                            ) {
                                groupSponsors.chunked(groupCols).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            gridGap,
                                            Alignment.CenterHorizontally
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        rowItems.forEach { sponsor ->
                                            val accent = AliveBrandColors[runningColorIndex % AliveBrandColors.size]
                                            runningColorIndex++
                                            key(sponsor.logoUrl ?: sponsor.name) {
                                                val logoModel = remember(sponsor.logoUrl, resolveImage) {
                                                    resolveImage(sponsor.logoUrl)
                                                }
                                                SponsorPhotoCard(
                                                    sponsor = sponsor,
                                                    logoModel = logoModel,
                                                    accentColor = accent,
                                                    tileAspectRatio = shape.tileAspectRatio,
                                                    innerPadding = shape.innerPadding,
                                                    onMeasuredAspectRatio = { ratio ->
                                                        val key = sponsor.logoUrl
                                                        if (!key.isNullOrBlank()) {
                                                            val prev = measuredRatios[key]
                                                            if (prev == null || kotlin.math.abs(prev - ratio) > 0.05f) {
                                                                measuredRatios[key] = ratio
                                                            }
                                                        }
                                                    },
                                                    onClick = {
                                                        sponsor.url?.takeIf { it.startsWith("http") }?.let { url ->
                                                            openUrl(context, url)
                                                        }
                                                    },
                                                    modifier = Modifier.width(tileWidth)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (groupIdx < groupedByShape.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                    thickness = 0.5.dp,
                                    color = ios.separator.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SponsorPhotoCard(
    sponsor: SponsorItem,
    logoModel: Any?,
    accentColor: Color,
    tileAspectRatio: Float,
    innerPadding: Dp,
    onMeasuredAspectRatio: (Float) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val onImageError = LocalImageErrorHandler.current
    val embeddedUrl = sponsor.url?.trim()?.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }
    var fallbackRemote by remember(logoModel, sponsor.logoUrl) { mutableStateOf(false) }
    var failed by remember(logoModel, sponsor.logoUrl) { mutableStateOf(false) }

    val activeModel: Any? = when {
        failed -> null
        fallbackRemote -> sponsor.logoUrl?.takeIf { it.startsWith("http") }
        else -> logoModel ?: sponsor.logoUrl?.takeIf { it.startsWith("http") }
    }

    val cardShape = RoundedCornerShape(13.dp)
    Surface(
        modifier = modifier.clip(cardShape),
        shape = cardShape,
        color = if (activeModel != null) Color.White else ios.groupedBackground,
        border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.5f))
    ) {
        // Sponsor photo with its link embedded directly on the image element
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(tileAspectRatio)
                .background(if (activeModel != null) Color.White else accentColor.copy(alpha = 0.12f))
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            if (activeModel != null) {
                AsyncImage(
                    model = buildSafeImageRequest(context, activeModel),
                    contentDescription = sponsor.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (embeddedUrl != null) Modifier.clickable(onClick = onClick) else Modifier),
                    contentScale = ContentScale.Fit,
                    onSuccess = { state ->
                        val size = state.painter.intrinsicSize
                        if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                            onMeasuredAspectRatio(size.width / size.height)
                        }
                    },
                    onError = {
                        if (!fallbackRemote && activeModel is File && !sponsor.logoUrl.isNullOrBlank()) {
                            onImageError(sponsor.logoUrl)
                            fallbackRemote = true
                        } else {
                            failed = true
                            onImageError(sponsor.logoUrl)
                        }
                    }
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.VolunteerActivism,
                    contentDescription = sponsor.name,
                    tint = accentColor,
                    modifier = Modifier
                        .size(26.dp)
                        .then(if (embeddedUrl != null) Modifier.clickable(onClick = onClick) else Modifier)
                )
            }
        }
    }
}

@Composable
private fun StationProfileCard(modifier: Modifier = Modifier) {
    val ios = LocalIosColors.current
    IosGroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.alive_logo),
                    contentDescription = "Alive 90.5FM",
                    modifier = Modifier
                        .height(112.dp)
                        .widthIn(max = 260.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Alive 90.5FM",
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                color = ios.labelPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Your Sound, Your Community",
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = AliveMagenta
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Operated by Cumberland Community Radio Inc. (2CCR), Alive 90.5FM " +
                        "broadcasts community music, local news, multicultural programs, " +
                        "youth voices, and local sport across The Hills, Parramatta, and " +
                        "Cumberland regions.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = ios.labelSecondary
            )
        }
    }
}

@Composable
private fun StudioContactSection(
    modifier: Modifier = Modifier,
    currentShowName: String? = null
) {
    val context = LocalContext.current
    val shoutOutBody = remember(currentShowName) {
        val clean = currentShowName?.trim().orEmpty()
        if (clean.isNotEmpty()) "Hi $clean team, " else "Hi Alive 90.5FM studio, "
    }
    Column(modifier = modifier.fillMaxWidth()) {
        IosSectionHeader("Studio & Contact")
        IosGroupedCard {
            IosSettingsRow(
                icon = Icons.Rounded.Sms,
                badgeColor = AliveMagenta,
                title = "Text the Studio (SMS)",
                subtitle = if (!currentShowName.isNullOrBlank()) {
                    "0405 905 905 • Text or shoutout to $currentShowName"
                } else {
                    "0405 905 905 • Studio SMS & shoutouts"
                },
                onClick = { openUrl(context, "sms:0405905905", smsBody = shoutOutBody) }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Call,
                badgeColor = AliveLime,
                title = "Call the Studio",
                subtitle = "0405 905 905",
                onClick = { openUrl(context, "tel:0405905905") }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Phone,
                badgeColor = AlivePurple,
                title = "Station Office",
                subtitle = "(02) 9686 3888 • Mon–Fri 9am–5pm, Sat–Sun 9am–12pm",
                onClick = { openUrl(context, "tel:0296863888") }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Email,
                badgeColor = AliveCyan,
                title = "Email",
                subtitle = "mail@alive905.com.au",
                onClick = { openUrl(context, "mailto:mail@alive905.com.au") }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.LocationOn,
                badgeColor = AliveOrange,
                title = "Studio Address",
                subtitle = "Building 9/92 Seven Hills Rd, Balcombe Heights Estate, Baulkham Hills NSW 2153",
                onClick = {
                    openUrl(
                        context,
                        "geo:0,0?q=Building+9+92+Seven+Hills+Road+Baulkham+Hills+NSW+2153"
                    )
                }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Language,
                badgeColor = AliveMagenta,
                title = "Official Website",
                onClick = { openUrl(context, "https://www.alive905.com.au") }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.VolunteerActivism,
                badgeColor = AliveLime,
                title = "Volunteer",
                onClick = { openUrl(context, RadioEndpoints.VOLUNTEER_URL) }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Favorite,
                badgeColor = AlivePurple,
                title = "Support / Donate",
                onClick = { openUrl(context, RadioEndpoints.DONATE_URL) }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.PrivacyTip,
                badgeColor = AliveCyan,
                title = "Policies and Procedures",
                onClick = { openUrl(context, RadioEndpoints.PROCEDURE_POLICY_URL) }
            )
            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Lock,
                badgeColor = AliveOrange,
                title = "Privacy Statement",
                onClick = { openUrl(context, RadioEndpoints.PRIVACY_STATEMENT_URL) }
            )

            IosSettingsDivider()
            IosSettingsRow(
                icon = Icons.Rounded.Lock,
                badgeColor = AliveMagenta,
                title = "Terms And Conditions",
                onClick = { openUrl(context, RadioEndpoints.TERMS_OF_SERVICE_URL) }
            )

        }
    }
}
@Composable
private fun AcknowledgementCard(modifier: Modifier = Modifier) {
    val ios = LocalIosColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        IosSectionHeader("Acknowledgement of Country")
        IosGroupedCard {
            Text(
                text = "We acknowledge the Traditional Owners of country throughout " +
                        "Australia and recognise their continuing connection to land, " +
                        "waters and culture.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = ios.labelSecondary,
                modifier = Modifier.padding(18.dp)
            )
        }
    }
}