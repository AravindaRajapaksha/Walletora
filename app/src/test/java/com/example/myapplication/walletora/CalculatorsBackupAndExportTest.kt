package com.example.myapplication.walletora

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.backup.BackupDecodeResult
import com.example.myapplication.walletora.backup.BackupOperationResult
import com.example.myapplication.walletora.backup.BackupRestoreManager
import com.example.myapplication.walletora.backup.PortableBackupCodec
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.InstallmentScheduleCalculator
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.ledger.FinancialLedgerEngine
import com.example.myapplication.walletora.domain.ledger.LedgerResult
import com.example.myapplication.walletora.domain.ledger.RecordExpenseRequest
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.PaymentMethod
import com.example.myapplication.walletora.domain.model.RecurrenceFrequency
import com.example.myapplication.walletora.domain.model.ReportDateRangePreset
import com.example.myapplication.walletora.export.CsvReportExporter
import com.example.myapplication.walletora.export.ExportReportPayload
import com.example.myapplication.walletora.export.PdfReportExporter
import com.example.myapplication.walletora.export.XlsxReportExporter
import com.example.myapplication.walletora.security.KeystoreCryptoManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CalculatorsBackupAndExportTest {

    @Test
    fun moneyParsingRoundingAndFormattingAreExact() {
        assertEquals(125050L, (Money.parseToMinorUnits("1,250.50") as Money.ParseResult.Success).minorUnits)
        assertEquals(500000L, (Money.parseToMinorUnits("5000") as Money.ParseResult.Success).minorUnits)
        assertEquals(4550L, (Money.parseToMinorUnits("45.5") as Money.ParseResult.Success).minorUnits)
        assertTrue(Money.parseToMinorUnits("0") is Money.ParseResult.Error)
        assertEquals(0L, (Money.parseToMinorUnits("0", allowZero = true) as Money.ParseResult.Success).minorUnits)
        assertTrue(Money.parseToMinorUnits("-10") is Money.ParseResult.Error)
        assertTrue(Money.parseToMinorUnits("12.345") is Money.ParseResult.Error)
        assertEquals(1235L, (Money.parseToMinorUnits("12.345", roundExtraDecimals = true) as Money.ParseResult.Success).minorUnits)
        assertTrue(Money.parseToMinorUnits("abc") is Money.ParseResult.Error)
        assertEquals("LKR 1,250.50", Money.format(125050L))
        assertEquals("LKR ••••••", Money.format(125050L, hideAmount = true))
    }

    @Test
    fun monthEndAndLeapYearRecurrenceSchedulesAreAccurate() {
        // Non-leap year: Jan 31, 2026 -> Feb 28, 2026 -> Mar 31, 2026 (preserving anchor=31)
        val feb2026 = RecurrenceDateCalculator.nextOccurrenceDate(
            currentDate = LocalDate.of(2026, 1, 31),
            frequency = RecurrenceFrequency.MONTHLY,
            dayOfMonthAnchor = 31,
        )
        assertEquals(LocalDate.of(2026, 2, 28), feb2026)

        val mar2026 = RecurrenceDateCalculator.nextOccurrenceDate(
            currentDate = feb2026,
            frequency = RecurrenceFrequency.MONTHLY,
            dayOfMonthAnchor = 31,
        )
        assertEquals(LocalDate.of(2026, 3, 31), mar2026)

        // Leap year: Jan 31, 2028 -> Feb 29, 2028 -> Mar 31, 2028
        val feb2028 = RecurrenceDateCalculator.nextOccurrenceDate(
            currentDate = LocalDate.of(2028, 1, 31),
            frequency = RecurrenceFrequency.MONTHLY,
            dayOfMonthAnchor = 31,
        )
        assertEquals(LocalDate.of(2028, 2, 29), feb2028)

        // Yearly leap day: Feb 29, 2024 -> Feb 28, 2025
        val yearly2025 = RecurrenceDateCalculator.nextOccurrenceDate(
            currentDate = LocalDate.of(2024, 2, 29),
            frequency = RecurrenceFrequency.YEARLY,
            dayOfMonthAnchor = 29,
        )
        assertEquals(LocalDate.of(2025, 2, 28), yearly2025)
    }

    @Test
    fun installmentScheduleDistributesRemainderMinorUnitsExactly() {
        // 10,000.00 / 3 = 3,333.34 + 3,333.33 + 3,333.33 == 10,000.00 exact!
        val slots = InstallmentScheduleCalculator.buildEqualSchedule(
            financedPrincipalMinor = 1_000_000L,
            installmentCount = 3,
            firstDueDate = LocalDate.of(2026, 12, 31),
            useMonthlyCalendarSteps = true,
        )
        assertEquals(3, slots.size)
        assertEquals(1_000_000L, slots.sumOf { it.expectedAmountMinor })
        assertTrue(InstallmentScheduleCalculator.validateScheduleSum(slots, 1_000_000L))
    }

    @Test
    fun encryptedBackupRestoreRejectsWrongPasswordAndCorruptedFileAndRestoresAtomically() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = WalletoraDatabase.createInMemoryForTest(context)
        try {
            val seeder = WalletoraDatabaseSeeder(db)
            seeder.ensureSeeded()
            val engine = FinancialLedgerEngine(db)
            val crypto = KeystoreCryptoManager(context = null)
            val manager = BackupRestoreManager(
                context = null,
                database = db,
                seeder = seeder,
                preferencesStore = null,
                attachmentStore = null,
                cryptoManager = crypto,
            )

            val bankId = (engine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "BOC",
                    nickname = "BOC Savings",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 25_000_00L,
                )
            ) as LedgerResult.Success).data
            assertTrue(
                engine.recordExpense(
                    RecordExpenseRequest(
                        amountMinor = 1_250_50L,
                        categoryId = "cat_exp_food",
                        paymentMethod = PaymentMethod.DEBIT_CARD,
                        sourceAccountId = bankId,
                        merchantOrRecipient = "Perera & Sons",
                    )
                ) is LedgerResult.Success
            )
            assertEquals(23_749_50L, db.ledgerDao().getAccountBalanceMinor(bankId))

            // Use 20,000 PBKDF2 iterations in unit test for fast execution while testing full AES-256-GCM flow
            val backupBytes = manager.buildEncryptedBackupBytes(
                password = "StrongBackupPassword!".toCharArray(),
                iterations = 20_000,
            )

            // 1. Wrong password must fail cleanly
            val wrongPw = manager.inspectAndDecodeBackupBytes(backupBytes, "WrongPassword123".toCharArray())
            assertTrue(wrongPw is BackupDecodeResult.WrongPassword)

            // 2. Corrupted / tampered ciphertext must fail authentication tag check
            val tampered = backupBytes.copyOf()
            tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
            val tamperedRes = manager.inspectAndDecodeBackupBytes(tampered, "StrongBackupPassword!".toCharArray())
            assertTrue(tamperedRes is BackupDecodeResult.WrongPassword || tamperedRes is BackupDecodeResult.CorruptedOrInvalid)

            // 3. Garbage file rejected
            val garbageRes = PortableBackupCodec(crypto).decode("not a backup".toByteArray(), "StrongBackupPassword!".toCharArray())
            assertTrue(garbageRes is BackupDecodeResult.CorruptedOrInvalid)

            // 4. Wipe DB completely, then restore atomically and verify exact ledger balance
            assertTrue(manager.resetAllFinancialData() is BackupOperationResult.Success)
            assertNull(db.coreDao().getAccountById(bankId))

            val decoded = manager.inspectAndDecodeBackupBytes(backupBytes, "StrongBackupPassword!".toCharArray())
            assertTrue(decoded is BackupDecodeResult.Success)
            val restoreRes = manager.restoreFromDecodedBundle((decoded as BackupDecodeResult.Success).bundle)
            assertTrue(restoreRes is BackupOperationResult.Success)
            assertEquals(23_749_50L, db.ledgerDao().getAccountBalanceMinor(bankId))
            assertEquals("BOC Savings", db.coreDao().getAccountById(bankId)?.nickname)
        } finally {
            db.close()
        }
    }

    @Test
    fun csvXlsxAndPdfReportExportsProduceValidFiles() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = WalletoraDatabase.createInMemoryForTest(context)
        try {
            WalletoraDatabaseSeeder(db).ensureSeeded()
            val engine = FinancialLedgerEngine(db)
            val bankId = (engine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "Sampath Bank",
                    nickname = "Sampath Main",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 50_000_00L,
                )
            ) as LedgerResult.Success).data
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 2_450_00L,
                    categoryId = "cat_exp_groceries",
                    paymentMethod = PaymentMethod.DEBIT_CARD,
                    sourceAccountId = bankId,
                    merchantOrRecipient = "Cargills Food City",
                )
            )

            val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH)
            val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
            val accounts = db.coreDao().getAllAccounts()
            val summary = ReportingCalculator.computeSummary(posted, accounts, range)
            val payload = ExportReportPayload(
                reportTitle = "Monthly Report",
                dateRange = range,
                summary = summary,
                transactions = posted,
                accountsById = accounts.associateBy { it.id },
                categoriesById = db.coreDao().getAllCategories().associateBy { it.id },
            )

            // CSV check
            val csvText = CsvReportExporter.generate(payload).toString(Charsets.UTF_8)
            assertTrue(csvText.contains("Walletora Financial Report"))
            assertTrue(csvText.contains("Cargills Food City"))
            assertTrue(csvText.contains("2,450.00"))

            // XLSX (OOXML ZIP) check
            val xlsxBytes = XlsxReportExporter.generate(payload)
            val zipEntries = mutableSetOf<String>()
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    zipEntries.add(e.name)
                    e = zis.nextEntry
                }
            }
            assertTrue("[Content_Types].xml" in zipEntries)
            assertTrue("xl/workbook.xml" in zipEntries)
            assertTrue("xl/worksheets/sheet1.xml" in zipEntries)
            assertTrue("xl/worksheets/sheet2.xml" in zipEntries)

            // PDF check
            val pdfBytes = PdfReportExporter.generate(payload)
            assertTrue(pdfBytes.size > 100)
            assertEquals("%PDF", pdfBytes.copyOfRange(0, 4).toString(Charsets.US_ASCII))
        } finally {
            db.close()
        }
    }
}
