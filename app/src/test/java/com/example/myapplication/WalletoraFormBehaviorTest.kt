package com.example.myapplication

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.ThemeMode
import com.example.myapplication.walletora.ui.components.WalletoraFullScreenFormDialog
import com.example.myapplication.walletora.ui.components.WalletoraTextField
import com.example.myapplication.walletora.ui.screens.AddAccountFormScreen
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp", application = Application::class)
class WalletoraFormBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun addAccountForm_scrollsToLastFieldAndSubmitsCompleteDataWithoutDuplicates() {
        val submitted = mutableListOf<CreateAccountRequest>()
        var closed = false

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                // Compact small-phone viewport (360x640dp)
                Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                    AddAccountFormScreen(
                        initialTypeName = AccountType.SAVINGS.name,
                        currency = "LKR",
                        isSaving = false,
                        onBack = { closed = true },
                        onSubmit = { req ->
                            submitted += req
                            closed = true
                        },
                    )
                }
            }
        }

        // Fill top fields
        composeRule.onNodeWithText("Account nickname").performScrollTo().performTextInput("Main BOC Savings")
        composeRule.onNodeWithText("Opening balance (optional)").performScrollTo().performTextInput("45000.50")
        composeRule.onNodeWithText("45000.50").assertExists()

        // Scroll down to lower fields including the very last input field (Notes)
        composeRule.onNodeWithText("Last 4 digits (optional)").performScrollTo().performTextInput("4321")
        composeRule.onNodeWithText("Notes (optional)").performScrollTo().performTextInput("Salary account")

        // Sticky Save Account button must remain visible, enabled, and clickable
        composeRule.onNodeWithText("Save Account").assertIsDisplayed().assertIsEnabled().performClick()

        assertEquals(1, submitted.size)
        assertTrue(closed)
        val req = submitted.single()
        assertEquals("Main BOC Savings", req.nickname)
        assertEquals(45_000_50L, req.openingBalanceMinor)
        assertEquals("4321", req.maskedAccountEnding)
        assertEquals("Salary account", req.notes)
    }

    @Test
    fun addAccountForm_unsavedChangesTriggerDiscardDialogAndKeepEditingPreservesData() {
        var closed = false

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                AddAccountFormScreen(
                    initialTypeName = AccountType.SAVINGS.name,
                    currency = "LKR",
                    isSaving = false,
                    onBack = { closed = true },
                    onSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Account nickname").performScrollTo().performTextInput("Sampath Everyday")
        composeRule.onNodeWithText("Opening balance (optional)").performScrollTo().performTextInput("12500")

        // Tap Cancel with unsaved edits
        composeRule.onNodeWithText("Cancel").performClick()

        // Verify exact required Discard dialog copy
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("You have unsaved changes. If you leave now, your changes will be lost.").assertIsDisplayed()
        composeRule.onNodeWithText("Keep Editing").assertIsDisplayed()
        composeRule.onNodeWithText("Discard Changes").assertIsDisplayed()
        assertFalse(closed)

        // Tap safe default Keep Editing -> dialog closes, ALL entered data remains intact
        composeRule.onNodeWithText("Keep Editing").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertFalse(closed)
        composeRule.onNodeWithText("Sampath Everyday").assertExists()
        composeRule.onNodeWithText("12500").assertExists()

        // Explicitly confirm Discard Changes -> form closes
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard Changes").performClick()
        assertTrue(closed)
    }

    @Test
    fun addAccountForm_cleanFormDismissesImmediatelyWithoutDiscardDialog() {
        var closed = false

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                AddAccountFormScreen(
                    initialTypeName = AccountType.SAVINGS.name,
                    currency = "LKR",
                    isSaving = false,
                    onBack = { closed = true },
                    onSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertTrue(closed)
    }

    @Test
    fun addAccountForm_failedSaveRetainsAllEnteredData() {
        var attempts = 0
        var closed = false

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                AddAccountFormScreen(
                    initialTypeName = AccountType.SAVINGS.name,
                    currency = "LKR",
                    isSaving = false,
                    onBack = { closed = true },
                    onSubmit = {
                        // Simulate failed DB save (does not close form)
                        attempts++
                    },
                )
            }
        }

        composeRule.onNodeWithText("Account nickname").performScrollTo().performTextInput("HNB Savings")
        composeRule.onNodeWithText("Opening balance (optional)").performScrollTo().performTextInput("8800")
        composeRule.onNodeWithText("Save Account").performClick()

        assertEquals(1, attempts)
        assertFalse(closed)
        composeRule.onNodeWithText("HNB Savings").assertExists()
        composeRule.onNodeWithText("8800").assertExists()
    }

    @Test
    fun addAccountForm_preservesEnteredDataAcrossConfigurationRecreation() {
        val restorationTester = StateRestorationTester(composeRule)

        restorationTester.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                AddAccountFormScreen(
                    initialTypeName = AccountType.SAVINGS.name,
                    currency = "LKR",
                    isSaving = false,
                    onBack = {},
                    onSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Account nickname").performScrollTo().performTextInput("Commercial Savings")
        composeRule.onNodeWithText("Opening balance (optional)").performScrollTo().performTextInput("95000")
        composeRule.onNodeWithText("Last 4 digits (optional)").performScrollTo().performTextInput("9012")
        composeRule.onNodeWithText("Notes (optional)").performScrollTo().performTextInput("Emergency reserve")

        // Emulate Activity recreation (rotation / process state restoration)
        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("Commercial Savings").assertExists()
        composeRule.onNodeWithText("95000").assertExists()
        composeRule.onNodeWithText("9012").assertExists()
        composeRule.onNodeWithText("Emergency reserve").assertExists()
    }

    @Test
    fun fullScreenFormDialog_darkModeLargeAccessibilityFontAndSmallScreenRemainsAccessible() {
        var dismissed = false
        var saved = false

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.5f)
            ) {
                WalletoraTheme(themeMode = ThemeMode.DARK) {
                    Box(modifier = Modifier.size(width = 320.dp, height = 540.dp)) {
                        var field1 by rememberSaveable { mutableStateOf("") }
                        var field2 by rememberSaveable { mutableStateOf("") }
                        var field3 by rememberSaveable { mutableStateOf("") }
                        WalletoraFullScreenFormDialog(
                            title = "Add Loan",
                            subtitle = "Dark + 1.5x font scale",
                            primaryActionLabel = "Save Loan",
                            primaryActionEnabled = field1.isNotBlank(),
                            isSaving = false,
                            hasUnsavedChanges = field1.isNotBlank() || field2.isNotBlank() || field3.isNotBlank(),
                            onDismissConfirmed = { dismissed = true },
                            onPrimaryAction = { saved = true },
                        ) {
                            WalletoraTextField(value = field1, onValueChange = { field1 = it }, label = "Counterparty")
                            WalletoraTextField(value = field2, onValueChange = { field2 = it }, label = "Loan Type")
                            WalletoraTextField(value = field3, onValueChange = { field3 = it }, label = "Final Notes Field")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("Counterparty").performScrollTo().performTextInput("Nimal")
        composeRule.onNodeWithText("Final Notes Field").performScrollTo().performTextInput("Repay next month")
        composeRule.onNodeWithText("Save Loan").assertIsDisplayed().assertIsEnabled()

        // Tapping Cancel with dirty data triggers Discard confirmation
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("Keep Editing").performClick()
        assertFalse(dismissed)

        // Data still intact and Save still works
        composeRule.onNodeWithText("Save Loan").performClick()
        assertTrue(saved)
    }
}
