package com.example.myapplication.walletora

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.FinancialSummaryMetrics
import com.example.myapplication.walletora.domain.model.ReportDateRangePreset
import com.example.myapplication.walletora.domain.model.ThemeMode
import com.example.myapplication.walletora.export.CsvReportExporter
import com.example.myapplication.walletora.export.ExportReportPayload
import com.example.myapplication.walletora.export.PdfReportExporter
import com.example.myapplication.walletora.export.XlsxReportExporter
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ElectricIndigoThemeAndExportTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lightThemeTokens_matchApprovedElectricIndigoPaletteAndSemanticColors() {
        var primary = Color.Unspecified
        var background = Color.Unspecified
        var surface = Color.Unspecified
        var primaryContainer = Color.Unspecified
        var heroBg = Color.Unspecified
        var heroAccent = Color.Unspecified
        var income = Color.Unspecified
        var expense = Color.Unspecified
        var warning = Color.Unspecified
        var transfer = Color.Unspecified

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                primary = MaterialTheme.colorScheme.primary
                background = MaterialTheme.colorScheme.background
                surface = MaterialTheme.colorScheme.surface
                primaryContainer = MaterialTheme.colorScheme.primaryContainer
                val s = WalletoraThemeTokens.semantic
                heroBg = s.heroBackground
                heroAccent = s.heroAccent
                income = s.income
                expense = s.expense
                warning = s.warning
                transfer = s.transfer
            }
        }
        composeRule.waitForIdle()

        assertEquals(Color(0xFF3730A3), primary)
        assertEquals(Color(0xFFF4F5FC), background)
        assertEquals(Color(0xFFFFFFFF), surface)
        assertEquals(Color(0xFFE0E7FF), primaryContainer)
        assertEquals(Color(0xFF3730A3), heroBg)
        assertEquals(Color(0xFFA5B4FC), heroAccent)
        // Meaningful financial semantic colors preserved
        assertEquals(Color(0xFF15803D), income)
        assertEquals(Color(0xFFB91C1C), expense)
        assertEquals(Color(0xFF92400E), warning)
        assertEquals(Color(0xFF2563EB), transfer)
    }

    @Test
    fun darkThemeTokens_matchApprovedElectricIndigoPaletteAndSemanticColors() {
        var primary = Color.Unspecified
        var onPrimary = Color.Unspecified
        var background = Color.Unspecified
        var surface = Color.Unspecified
        var primaryContainer = Color.Unspecified
        var heroBg = Color.Unspecified
        var income = Color.Unspecified
        var expense = Color.Unspecified
        var warning = Color.Unspecified
        var transfer = Color.Unspecified

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                primary = MaterialTheme.colorScheme.primary
                onPrimary = MaterialTheme.colorScheme.onPrimary
                background = MaterialTheme.colorScheme.background
                surface = MaterialTheme.colorScheme.surface
                primaryContainer = MaterialTheme.colorScheme.primaryContainer
                val s = WalletoraThemeTokens.semantic
                heroBg = s.heroBackground
                income = s.income
                expense = s.expense
                warning = s.warning
                transfer = s.transfer
            }
        }
        composeRule.waitForIdle()

        assertEquals(Color(0xFFA5B4FC), primary)
        assertEquals(Color(0xFF17182C), onPrimary)
        assertEquals(Color(0xFF131427), background)
        assertEquals(Color(0xFF1B1D34), surface)
        assertEquals(Color(0xFF3730A3), primaryContainer)
        assertEquals(Color(0xFF3730A3), heroBg)
        // Meaningful dark financial semantic colors preserved
        assertEquals(Color(0xFF86EFAC), income)
        assertEquals(Color(0xFFFDA4AF), expense)
        assertEquals(Color(0xFFFCD34D), warning)
        assertEquals(Color(0xFF93C5FD), transfer)
    }

    @Test
    fun pdfAndXlsxExports_useElectricIndigoBrandingAndPreserveRawCsvFormat() {
        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH)
        val payload = ExportReportPayload(
            reportTitle = "Monthly Financial Statement",
            dateRange = range,
            summary = FinancialSummaryMetrics(
                openingLiquidBalanceMinor = 50_000_00L,
                closingLiquidBalanceMinor = 62_500_00L,
                totalBankBalanceMinor = 55_000_00L,
                totalCashBalanceMinor = 7_500_00L,
                earnedIncomeMinor = 25_000_00L,
                grossExpensesMinor = 12_500_00L,
                refundsMinor = 0L,
                netRecognizedExpensesMinor = 12_500_00L,
                externalCashInflowsMinor = 25_000_00L,
                externalCashOutflowsMinor = 12_500_00L,
                netCashFlowMinor = 12_500_00L,
                internalTransfersTotalMinor = 5_000_00L,
                outstandingCreditCardDebtMinor = 0L,
                outstandingLoanPayablesMinor = 0L,
                outstandingInstallmentsMinor = 0L,
                totalOutstandingLiabilitiesMinor = 0L,
                totalOutstandingReceivablesMinor = 0L,
            ),
            transactions = emptyList(),
            accountsById = emptyMap(),
            categoriesById = emptyMap(),
        )

        // 1. PDF uses Electric Indigo (#3730A3 -> 0.216 0.188 0.639) + Accent (#A5B4FC -> 0.647 0.706 0.988)
        val pdfText = PdfReportExporter.generate(payload).toString(Charsets.ISO_8859_1)
        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue("PDF header must use Electric Indigo #3730A3", pdfText.contains("0.216 0.188 0.639 rg"))
        assertTrue("PDF accent stripe must use #A5B4FC", pdfText.contains("0.647 0.706 0.988 rg"))
        assertFalse("Old green PDF header color must be removed", pdfText.contains("0.063 0.239 0.196"))

        // 2. XLSX styles.xml uses Electric Indigo FF3730A3 (not old green FF103D32)
        val xlsxBytes = XlsxReportExporter.generate(payload)
        var stylesXml = ""
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "xl/styles.xml") {
                    stylesXml = zis.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        assertTrue("XLSX header style must use Electric Indigo FF3730A3", stylesXml.contains("FF3730A3"))
        assertFalse("Old green XLSX header color must be removed", stylesXml.contains("FF103D32"))

        // 3. CSV remains unstyled raw data
        val csvText = CsvReportExporter.generate(payload).toString(Charsets.UTF_8)
        assertTrue(csvText.contains("Total Earned Income,25000"))
        assertFalse(csvText.contains("#3730A3"))
    }
}
