package com.hussein.mawaqit.presentation.invocations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hussein.mawaqit.R
import com.hussein.mawaqit.domain.InvocationItem
import com.hussein.mawaqit.presentation.shared.BackButton
import com.hussein.mawaqit.presentation.shared.ErrorContent
import com.hussein.mawaqit.presentation.shared.FastScrollableLayout
import com.hussein.mawaqit.presentation.shared.LoadingContent
import com.hussein.mawaqit.ui.theme.MawaqitTheme
import com.hussein.mawaqit.ui.theme.quranFontFamily
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvocationsScreen(
    categoryId: Int,
    onBack: () -> Unit,
    viewModel: AzkarViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(categoryId) {
        viewModel.selectCategory(categoryId)
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        modifier = Modifier.padding(4.dp),
                        text = uiState.currentCategory?.title ?: stringResource(R.string.azkar),
                        fontFamily = quranFontFamily,
                        fontWeight = FontWeight.Medium
                    )
                },
                navigationIcon = {
                    BackButton(onClick = onBack)
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        if (uiState.isLoadingItems) {
            LoadingContent(modifier = Modifier
                .fillMaxSize()
                .padding(padding))
        } else if (uiState.itemsError != null || uiState.error != null) {
            ErrorContent(
                message = uiState.itemsError ?: uiState.error ?: "Unknown error",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            val lazyListState = rememberLazyListState()

            FastScrollableLayout(
                lazyListState = lazyListState,
                indicatorText = { index ->
                    if (index in uiState.items.indices) "${index + 1}" else null
                }
            ) {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + 32.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(
                        uiState.items,
                        key = { index, _ -> index }
                    ) { index, invocation ->
                        InvocationListItem(index = index + 1, invocation = invocation)
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
fun InvocationListItem(
    index: Int,
    invocation: InvocationItem,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MawaqitTheme.appShapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = null // Can add border if needed for more expressive look
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            // Index badge
            Surface(
                shape = MawaqitTheme.appShapes.circle,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = index.toString(),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(16.dp))

            // Arabic zikr text — RTL
            Text(
                fontFamily = quranFontFamily,
                text = invocation.text,
                style = MaterialTheme.typography.headlineSmall.copy(
                    lineHeight = 40.sp,
                    fontSize = 22.sp
                ),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Repeat count — only show if > 1
            if (invocation.repeat != null && invocation.repeat > 1) {
                Spacer(Modifier.height(20.dp))
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    shape = MawaqitTheme.appShapes.circle,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Repeat ${invocation.repeat} times",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Bless/Benefit text
            if (!invocation.bless.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = invocation.bless,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
