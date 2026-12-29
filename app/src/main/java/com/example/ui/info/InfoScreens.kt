package com.example.ui.info

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R

@Composable
private fun InfoScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("info_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SectionCard(title: String, body: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun TermsScreen(onBack: () -> Unit) {
    InfoScaffold(title = stringResource(R.string.menu_terms_conditions), onBack = onBack) {
        Text(
            text = stringResource(R.string.terms_updated),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SectionCard(
            title = stringResource(R.string.terms_section_1_title),
            body = stringResource(R.string.terms_section_1_body)
        )
        SectionCard(
            title = stringResource(R.string.terms_section_2_title),
            body = stringResource(R.string.terms_section_2_body)
        )
        SectionCard(
            title = stringResource(R.string.terms_section_3_title),
            body = stringResource(R.string.terms_section_3_body)
        )
        SectionCard(
            title = stringResource(R.string.terms_section_4_title),
            body = stringResource(R.string.terms_section_4_body)
        )
        SectionCard(
            title = stringResource(R.string.terms_section_5_title),
            body = stringResource(R.string.terms_section_5_body)
        )
        SectionCard(
            title = stringResource(R.string.terms_section_6_title),
            body = stringResource(R.string.terms_section_6_body)
        )
    }
}

@Composable
fun PrivacyPolicyScreen(
    isPrivacyOptionsRequired: Boolean,
    onOpenPrivacyOptions: () -> Unit,
    onOpenGooglePolicy: () -> Unit,
    onBack: () -> Unit
) {
    InfoScaffold(title = stringResource(R.string.menu_privacy_policy), onBack = onBack) {
        Text(
            text = stringResource(R.string.privacy_updated),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SectionCard(
            title = stringResource(R.string.privacy_section_1_title),
            body = stringResource(R.string.privacy_section_1_body)
        )
        SectionCard(
            title = stringResource(R.string.privacy_section_2_title),
            body = stringResource(R.string.privacy_section_2_body)
        )
        SectionCard(
            title = stringResource(R.string.privacy_section_3_title),
            body = stringResource(R.string.privacy_section_3_body)
        )
        SectionCard(
            title = stringResource(R.string.privacy_section_4_title),
            body = stringResource(R.string.privacy_section_4_body)
        )
        SectionCard(
            title = stringResource(R.string.privacy_section_5_title),
            body = stringResource(R.string.privacy_section_5_body)
        )
        SectionCard(
            title = stringResource(R.string.privacy_section_6_title),
            body = stringResource(R.string.privacy_section_6_body)
        )

        if (isPrivacyOptionsRequired) {
            Button(
                onClick = onOpenPrivacyOptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("privacy_manage_consent_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PrivacyTip,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.privacy_manage_consent))
            }
        }

        OutlinedButton(
            onClick = onOpenGooglePolicy,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("privacy_google_link_button")
        ) {
            Text(stringResource(R.string.privacy_open_google_policy))
        }
    }
}

@Composable
fun AboutScreen(
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTerms: () -> Unit,
    onBack: () -> Unit
) {
    InfoScaffold(title = stringResource(R.string.menu_about), onBack = onBack) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ali_scanner_bg_square_1798532617742),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SectionCard(
            title = stringResource(R.string.about_features_heading),
            body = stringResource(R.string.about_features_body)
        )
        SectionCard(
            title = stringResource(R.string.about_roadmap_heading),
            body = stringResource(R.string.about_roadmap_body)
        )
        SectionCard(
            title = stringResource(R.string.about_licenses_heading),
            body = stringResource(R.string.about_licenses_body)
        )

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.about_legal_heading),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = onOpenPrivacyPolicy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_privacy_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Policy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.menu_privacy_policy))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = onOpenTerms,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_terms_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.menu_terms_conditions))
                }
            }
        }
    }
}
