package com.example.myapplication

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.myapplication.ui.help.HelpScreenContent
import com.example.myapplication.ui.help.OnboardingOverlay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HelpUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun hilfeFindetArtikelkorrektur() {
        compose.setContent { MaterialTheme { HelpScreenContent(onDismiss = {}, onStartTour = {}) } }
        compose.onNodeWithText(context.getString(R.string.help_search_placeholder)).performTextInput("Artikel7")
        compose.onNodeWithText(context.getString(R.string.help_article7_correction_title)).assertIsDisplayed()
    }

    @Test fun tourBleibtAufKleinerFlaecheBedienbar() {
        var finished = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp).height(320.dp)) {
                    OnboardingOverlay(emptyMap(), onFinish = { finished++ }, onSkip = {})
                }
            }
        }
        repeat(4) { compose.onNodeWithText(context.getString(R.string.onboarding_btn_next)).performClick() }
        compose.onNodeWithText(context.getString(R.string.onboarding_btn_finish)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, finished) }
    }
}
