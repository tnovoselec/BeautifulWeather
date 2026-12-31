package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.RecentCitiesLru
import com.tnovoselec.beautifulweather.presentation.CitySearchUiState
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors

private val LocationBottomBg = Color(0xFF473134)
private val LocationCardBg = Color.White.copy(alpha = 0.09f)
private val LocationCardBorder = Color.White.copy(alpha = 0.14f)
private val LocationActiveBorder = WeatherColors.MorningBg.copy(alpha = 0.75f)
private val LocationFieldBg = Color.Black.copy(alpha = 0.26f)
private val LocationSelectedTextColor = Color(0xFF2B1D1E)

/**
 * Full-bleed warm-dusk Location Picker overlay letting users toggle between device geolocation
 * ("Current Location") and searching for any city worldwide via OpenWeatherMap Direct Geocoding.
 *
 * Satisfies REQ-705 and REQ-706.
 */
@Composable
fun LocationPickerScreen(
    locationPreference: LocationPreference,
    searchState: CitySearchUiState,
    onQueryChanged: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSelectCurrentLocation: () -> Unit,
    onSelectCity: (CitySearchResult) -> Unit,
    onClose: () -> Unit,
    recentCities: List<CitySearchResult> = emptyList(),
    onRemoveRecentCity: (CitySearchResult) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val safeInsets = WindowInsets.systemBars
        .union(WindowInsets.displayCutout)
        .union(WindowInsets.ime)
    val isCurrentLocation = locationPreference is LocationPreference.CurrentLocation
    val activeCustomCity = locationPreference as? LocationPreference.CustomCity

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(WeatherColors.NightBg, LocationBottomBg),
                ),
            )
            // Consume unhandled touches so underlying forecast bands cannot be tapped while open,
            // without merging child accessibility semantics.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .windowInsetsPadding(safeInsets)
            .testTag("location_picker_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Location",
                    color = WeatherColors.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("location_picker_title"),
                )

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LocationCardBg)
                        .border(1.dp, LocationCardBorder, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onClose)
                        .semantics { contentDescription = "Close location picker" }
                        .testTag("location_close_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    LocationCloseGlyph(
                        color = WeatherColors.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Current Location card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocationCardBg)
                    .border(
                        width = if (isCurrentLocation) 1.5.dp else 1.dp,
                        color = if (isCurrentLocation) LocationActiveBorder else LocationCardBorder,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .clickable(role = Role.Button, onClick = onSelectCurrentLocation)
                    .semantics { selected = isCurrentLocation }
                    .testTag("location_current_button")
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isCurrentLocation) {
                                    WeatherColors.MorningBg
                                } else {
                                    LocationFieldBg
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        CurrentLocationGlyph(
                            color = if (isCurrentLocation) {
                                LocationSelectedTextColor
                            } else {
                                WeatherColors.MorningBg
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Current Location",
                            color = WeatherColors.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Use your device's geolocation",
                            color = WeatherColors.White.copy(alpha = 0.68f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (isCurrentLocation) {
                    Spacer(modifier = Modifier.width(10.dp))
                    ActivePillBadge(testTag = "location_current_active_badge")
                }
            }

            if (activeCustomCity != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LocationCardBg)
                        .border(1.dp, LocationActiveBorder, RoundedCornerShape(14.dp))
                        .testTag("location_active_city_card")
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LocationPinGlyph(
                            color = WeatherColors.MorningBg,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeCustomCity.name,
                                color = WeatherColors.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (activeCustomCity.subtitle.isNotEmpty()) {
                                Text(
                                    text = activeCustomCity.subtitle,
                                    color = WeatherColors.White.copy(alpha = 0.68f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))
                    ActivePillBadge(testTag = "location_custom_active_badge")
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Search City card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocationCardBg)
                    .border(1.dp, LocationCardBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = "SEARCH CITY",
                    color = WeatherColors.SectionLabelCream,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Search input field
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LocationFieldBg)
                        .border(1.dp, LocationCardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchMagnifierGlyph(
                        color = WeatherColors.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp),
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (searchState.query.isEmpty()) {
                            Text(
                                text = "Search city...",
                                color = WeatherColors.White.copy(alpha = 0.48f),
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchState.query,
                            onValueChange = onQueryChanged,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = WeatherColors.White,
                                fontSize = 16.sp,
                            ),
                            cursorBrush = SolidColor(WeatherColors.MorningBg),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("location_search_input"),
                        )
                    }

                    if (searchState.isSearching) {
                        Spacer(modifier = Modifier.width(8.dp))
                        CircularProgressIndicator(
                            color = WeatherColors.MorningBg,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .size(16.dp)
                                .testTag("location_search_loading"),
                        )
                    } else if (searchState.query.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClick = onClearQuery)
                                .semantics { contentDescription = "Clear search" }
                                .testTag("location_search_clear"),
                            contentAlignment = Alignment.Center,
                        ) {
                            LocationCloseGlyph(
                                color = WeatherColors.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when {
                    searchState.errorMessage != null -> {
                        Text(
                            text = searchState.errorMessage,
                            color = WeatherColors.MorningBg,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("location_search_error"),
                        )
                    }

                    searchState.results.isNotEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("location_search_results"),
                        ) {
                            searchState.results.forEachIndexed { index, city ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = Color.White.copy(alpha = 0.08f),
                                        thickness = 1.dp,
                                    )
                                }
                                CityResultRow(
                                    city = city,
                                    index = index,
                                    onClick = { onSelectCity(city) },
                                )
                            }
                        }
                    }

                    searchState.hasSearched && !searchState.isSearching -> {
                        Text(
                            text = "No cities found for \"${searchState.query.trim()}\".",
                            color = WeatherColors.White.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .testTag("location_search_empty"),
                        )
                    }

                    else -> {
                        Text(
                            text = "Type at least 2 characters to search any city worldwide.",
                            color = WeatherColors.White.copy(alpha = 0.62f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }

            if (searchState.query.isBlank() && recentCities.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LocationCardBg)
                        .border(1.dp, LocationCardBorder, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                        .testTag("recent_cities_card"),
                ) {
                    Text(
                        text = "RECENT CITIES",
                        color = WeatherColors.SectionLabelCream,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val activeCustomKey = activeCustomCity?.let {
                        RecentCitiesLru.identityKey(
                            CitySearchResult(
                                name = it.name,
                                state = it.state,
                                country = it.country,
                                coordinates = it.coordinates,
                            ),
                        )
                    }

                    recentCities.forEachIndexed { index, city ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 1.dp,
                            )
                        }
                        RecentCityRow(
                            city = city,
                            index = index,
                            isActive = activeCustomKey != null &&
                                activeCustomKey == RecentCitiesLru.identityKey(city),
                            onSelect = { onSelectCity(city) },
                            onRemove = { onRemoveRecentCity(city) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePillBadge(
    testTag: String,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WeatherColors.MorningBg)
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .testTag(testTag),
    ) {
        Text(
            text = "Active",
            color = LocationSelectedTextColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CityResultRow(
    city: CitySearchResult,
    index: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("city_result_$index")
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LocationPinGlyph(
                color = WeatherColors.SectionLabelCream.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = city.name,
                    color = WeatherColors.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (city.subtitle.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = city.subtitle,
                        color = WeatherColors.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CurrentLocationGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.11f
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringRadius = size.minDimension * 0.28f
        val innerDot = size.minDimension * 0.09f
        val outerTick = size.minDimension * 0.46f

        drawCircle(
            color = color,
            radius = ringRadius,
            center = center,
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = color,
            radius = innerDot,
            center = center,
        )
        // North, South, East, West ticks
        drawLine(
            color = color,
            start = Offset(center.x, center.y - ringRadius),
            end = Offset(center.x, center.y - outerTick),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(center.x, center.y + ringRadius),
            end = Offset(center.x, center.y + outerTick),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(center.x - ringRadius, center.y),
            end = Offset(center.x - outerTick, center.y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(center.x + ringRadius, center.y),
            end = Offset(center.x + outerTick, center.y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun LocationPinGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.11f
        val cx = size.width / 2f
        val cy = size.height * 0.37f
        val r = size.minDimension * 0.26f

        val path = Path().apply {
            moveTo(cx, size.height * 0.90f)
            cubicTo(
                cx - r * 1.15f,
                size.height * 0.62f,
                cx - r * 1.25f,
                cy - r * 0.2f,
                cx - r,
                cy,
            )
            cubicTo(
                cx - r,
                cy - r * 0.95f,
                cx + r,
                cy - r * 0.95f,
                cx + r,
                cy,
            )
            cubicTo(
                cx + r * 1.25f,
                cy - r * 0.2f,
                cx + r * 1.15f,
                size.height * 0.62f,
                cx,
                size.height * 0.90f,
            )
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
        drawCircle(
            color = color,
            radius = r * 0.34f,
            center = Offset(cx, cy),
        )
    }
}

@Composable
private fun SearchMagnifierGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.13f
        val radius = size.minDimension * 0.30f
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width = stroke),
        )
        drawLine(
            color = color,
            start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
            end = Offset(size.width * 0.88f, size.height * 0.88f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun RecentCityRow(
    city: CitySearchResult,
    index: Int,
    isActive: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onSelect)
                .testTag("recent_city_$index")
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HistoryClockGlyph(
                color = if (isActive) {
                    WeatherColors.MorningBg
                } else {
                    WeatherColors.SectionLabelCream.copy(alpha = 0.78f)
                },
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = city.name,
                    color = WeatherColors.White,
                    fontSize = 15.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (city.subtitle.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = city.subtitle,
                        color = WeatherColors.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = "Remove ${city.name} from recent cities" }
                .testTag("recent_city_remove_$index"),
            contentAlignment = Alignment.Center,
        ) {
            LocationCloseGlyph(
                color = WeatherColors.White.copy(alpha = 0.55f),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun HistoryClockGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.11f
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.40f
        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width = stroke),
        )
        // Clock hands (12 o'clock & ~4 o'clock)
        drawLine(
            color = color,
            start = center,
            end = Offset(center.x, center.y - radius * 0.56f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = center,
            end = Offset(center.x + radius * 0.42f, center.y + radius * 0.24f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun LocationCloseGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.14f
        val inset = stroke
        drawLine(
            color = color,
            start = Offset(inset, inset),
            end = Offset(size.width - inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width - inset, inset),
            end = Offset(inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
