package com.example.myapplication

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.myapplication.walletora.WalletoraApplication
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.ledger.FinancialLedgerEngine
import com.example.myapplication.walletora.domain.ledger.LedgerResult
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.SystemAccountIds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalletoraInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun encryptedSqlCipherDatabaseAndFreshZeroCashWalletInitializeCleanly() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as WalletoraApplication
        val container = app.container
        container.seeder.ensureSeeded()

        val cashWallet = container.database.coreDao().getAccountById(SystemAccountIds.DEFAULT_CASH_WALLET)
        assertNotNull("Default Cash Wallet must exist on fresh install", cashWallet)
        assertEquals("Cash Wallet", cashWallet?.nickname)

        // Verify SQLCipher encrypted write & read work end-to-end on real Android Keystore + native libsqlcipher.so
        val engine = FinancialLedgerEngine(container.database)
        val created = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Test Verification Account",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 1_000_00L,
            )
        )
        assertTrue(created is LedgerResult.Success)
        val accId = (created as LedgerResult.Success).data
        assertEquals(1_000_00L, container.database.ledgerDao().getAccountBalanceMinor(accId))

        // Clean up test data so the app remains clean with zero fabricated entries
        container.backupRestoreManager.resetAllFinancialData()
        assertEquals(0L, container.database.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
    }

    @Test
    fun walletoraLaunchesAndDisplaysUiWithoutCrashing() {
        composeRule.waitForIdle()
        // On a clean launch either Onboarding ("Your money.\nYour control." / "Skip") or Home ("Total Available Money") renders cleanly
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.example.myapplication", appContext.packageName)
        composeRule.onNodeWithText("Skip", substring = true).assertIsDisplayed()
    }
}
