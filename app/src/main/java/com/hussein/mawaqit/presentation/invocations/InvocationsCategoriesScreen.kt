package com.hussein.mawaqit.presentation.invocations

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hussein.mawaqit.R
import com.hussein.mawaqit.presentation.shared.BackButton
import com.hussein.mawaqit.presentation.shared.FastScrollableLayout
import com.hussein.mawaqit.presentation.shared.LoadingContent
import com.hussein.mawaqit.ui.theme.MawaqitTheme
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzkarCategoriesScreen(
    onCategorySelected: (id: Int) -> Unit,
    viewModel: AzkarViewModel = koinViewModel(),
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories = uiState.categories
    val isLoading = uiState.isSyncing && categories.isEmpty()
    
    val featuredCategories = categories.filter { it.highlight }.map { it.id to it.title }
    val remainingCategories = categories.filter { !it.highlight }.map { it.id to it.title }

    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    scrollBehavior = topAppBarScrollBehavior,
                    title = { Text(stringResource(R.string.invocation_title), fontWeight = FontWeight.Black) },
                    navigationIcon = {
                        BackButton(onClick = onBack)
                    },
                    actions = {}
                )
                if (uiState.isSyncing) {
                    LinearProgressIndicator(
                        progress = { uiState.syncProgress },
                        modifier = Modifier.fillMaxWidth(),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    ) { padding ->
        if (isLoading) {
            LoadingContent(modifier = Modifier.fillMaxSize())
        } else if (categories.isEmpty()) {
            EmptyAzkarContent(
                isOffline = uiState.isOffline,
                isSyncing = uiState.isSyncing,
                error = uiState.error,
                onSync = { viewModel.syncAzkar() },
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            )
        } else {
            val lazyListState = rememberLazyListState()

            FastScrollableLayout(
                lazyListState = lazyListState,
                indicatorText = { index ->
                    val offsetIndex = if (featuredCategories.isNotEmpty()) index - 2 else index - 1
                    remainingCategories.getOrNull(offsetIndex)?.second
                }
            ) {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    if (featuredCategories.isNotEmpty()) {
                        item {
                            FeaturedAzkarSection(
                                categories = featuredCategories,
                                onCategorySelected = onCategorySelected
                            )
                        }
                    }
                    
                    item {
                        Text(
                            text = "All Azkar",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    
                    items(remainingCategories, key = { it.first }) { (id, title) ->
                        CategoryListItem(
                            title = title,
                            onClick = { onCategorySelected(id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAzkarContent(
    isOffline: Boolean,
    isSyncing: Boolean,
    error: String?,
    onSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tasbih),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (error != null) "Sync Failed" else "No Azkar loaded",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = error ?: if (isOffline) "Please connect to the internet to download Azkar data." 
                   else "Download Azkar collection to read them offline anytime.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onSync,
            enabled = !isOffline && !isSyncing,
            shape = MawaqitTheme.appShapes.small
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Syncing...")
            } else {
                Text(if (error != null) "Try Again" else "Download Now")
            }
        }
        if (isOffline) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Offline Mode",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}


@Composable
private fun FeaturedAzkarSection(
    categories: List<Pair<Int, String>>,
    onCategorySelected: (index: Int) -> Unit
) {
    Row(modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        categories.forEach { (index, title) ->
            FeaturedAzkarCard(
                title = title,
                label = when (index) {
                    0 -> "Evening"
                    1 -> "Morning"
                    2 -> "After prayer"
                    else -> "Common"
                },
                onClick = { onCategorySelected(index) }
            )
        }

    }
}

@Composable
private fun FeaturedAzkarCard(
    title: String,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .width(210.dp)
            .height(132.dp),
        shape = MawaqitTheme.appShapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Surface(
                shape = MawaqitTheme.appShapes.circle,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CategoryListItem(
    title: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )

        }
    }
}
