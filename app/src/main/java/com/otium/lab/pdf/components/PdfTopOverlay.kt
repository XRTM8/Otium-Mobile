package com.otium.lab.pdf.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.shared.theme.OtiumMotion

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PdfTopOverlay(
    visible: Boolean,
    title: String,
    currentPage: Int,
    pageCount: Int,
    barBg: Color,
    textColor: Color,
    isBookmarked: Boolean = false,
    isSavedToLibrary: Boolean = true,
    isOrientationLocked: Boolean = false,
    onSaveToLibrary: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onToggleBookmark: () -> Unit = {},
    onOpenToc: () -> Unit = {},
    onOpenDisplayOptions: () -> Unit = {},
    onToggleScreenOrientation: () -> Unit = {},
    onInteraction: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val bookmarkScale by animateFloatAsState(
        targetValue = if (isBookmarked) 1.14f else 1f,
        animationSpec = OtiumMotion.popSpring(),
        label = "bookmark_pop"
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(OtiumMotion.chromeTween()) + slideInVertically(OtiumMotion.chromeTween()) { -it / 3 },
        exit = fadeOut(OtiumMotion.chromeTween()) + slideOutVertically(OtiumMotion.chromeTween()) { -it / 3 },
        modifier = modifier
    ) {
        val topSafeInsets = WindowInsets.statusBarsIgnoringVisibility
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(barBg.copy(alpha = 0.94f))
                .windowInsetsPadding(topSafeInsets)
        ) {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Column {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        )
                        if (pageCount > 0) {
                            val percent = ((currentPage.toFloat() / pageCount.toFloat()) * 100f).toInt().coerceIn(0, 100)
                            val pageText = stringResource(R.string.page_of_total, currentPage, pageCount)
                            Text(
                                text = if (pageCount > 1) "$pageText · \u2066$percent%\u2069" else pageText,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = textColor.copy(alpha = 0.72f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = textColor
                        )
                    }
                },
                actions = {
                    if (!isSavedToLibrary) {
                        IconButton(onClick = { onInteraction(); onSaveToLibrary() }, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryAdd,
                                contentDescription = stringResource(R.string.save_to_library),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    IconButton(onClick = { onInteraction(); onOpenSearch() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.quick_search),
                            tint = textColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onInteraction()
                        onToggleBookmark()
                    }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = stringResource(if (isBookmarked) R.string.bookmark_remove else R.string.bookmark_add),
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else textColor,
                            modifier = Modifier.size(21.dp).graphicsLayer(scaleX = bookmarkScale, scaleY = bookmarkScale)
                        )
                    }
                    IconButton(onClick = { onInteraction(); onOpenToc() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = stringResource(R.string.toc_and_annotations),
                            tint = textColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onInteraction()
                        onToggleScreenOrientation()
                    }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = if (isOrientationLocked) Icons.Rounded.ScreenLockRotation else Icons.Rounded.ScreenRotation,
                            contentDescription = stringResource(R.string.orientation_lock_title),
                            tint = if (isOrientationLocked) MaterialTheme.colorScheme.primary else textColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = { onInteraction(); onOpenDisplayOptions() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.display_options_title),
                            tint = textColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
            HorizontalDivider(thickness = 0.5.dp, color = textColor.copy(alpha = 0.12f))
        }
    }
}
