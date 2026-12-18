# Asia Minimart

## 3.6 · Cashier savings

Discounted items show the original unit price crossed out, the current unit price and the total saved across all units on that row. The percentage compares the current price with the regular product price. Bill discounts remain separate. The customer display is unchanged.

Finish any open bill, back up SQLite in Settings, and install AsiaMinimart-v3.6.apk over the existing app.

## 3.5 · Cashier discounts

Back up SQLite in Settings and finish any open bill before installing AsiaMinimart-v3.5.apk over the existing app.

- Edit a product and use Product discount to save a new effective unit price. A percentage is converted to a fixed price on save. Clear both fields to restore the regular price.
- Tap Item discount beside a bill item to see cost if available and adjust all units of that item for this sale. The starting price includes any product discount.
- Tap Bill discount beside Total after all items are entered. It applies to the reduced subtotal. Changing items clears the bill discount.
- Enter the final amount or a percentage off. Check the preview before applying. Reset price removes the adjustment.
- Customers see only amounts charged. When a bill discount cannot divide evenly, a product may appear on two lines with unit prices one cent apart.

## Update to 3.4

Finish any open bill and export a local SQLite backup through Settings before updating. Install AsiaMinimart-v3.4.apk over the existing register. Do not uninstall or clear data. The package identifier and signing key are unchanged.

## Telegram reports

Telegram settings save independently. No HTTPS URL is needed. Use **Settings → Webhook settings** only for a separate webhook destination. When enabling a webhook, enter its HTTPS URL. Existing active destinations are preserved when you edit Telegram.

Open **Settings → Telegram settings**. Use a dedicated Telegram bot and start a private conversation with it. Enter its token and your positive numeric private chat ID, enable the bot, select **Allow report commands including profit** and/or **Send daily closing summary**, then save preferences. Enabling a bot also enables per-sale messages. Existing bots keep reports off until enabled. Keep the token private and restrict register settings access to trusted staff.

The app checks enabled command bots every 15 seconds while the register is in the foreground, including the lock screen. Use one register per command bot with no Telegram webhook or other update receiver. Only commands from the configured private account are accepted. Send `/help` to see commands. Daily closing starts after the first midnight following activation. The next active check sends the previous calendar day using register time. If several days are missed, use a dated report for earlier days. Delivery requires internet access.

| Command | Result |
| --- | --- |
| /today, /yesterday | Sales, refunds, voids and net sales |
| /month 2026-11 | Monthly totals by payment method. Omit the month for this month |
| /profit | Estimated gross profit before refunds using current costs, with cost coverage |
| /top10 | Ten best sellers by units before returns |
| /refunds | Refund and void counts and amounts |
| /compare | Net sales for two consecutive days |
| /report | Daily totals with bill counts and net amounts by payment method |

The last five commands accept a date, for example `/report 2026-09-10`, and default to today. All reports combine register and Excel records. Profit uses the source profit column for imported sales and current costs for register items, before refunds. Products and profit can appear in requested reports. Existing per-sale alerts exclude those details.

## Import sales history

Copy the original 收银员业绩 .xls to the register. Open **Sales → Import sales (.xls)**. Check the dates, new lines, previously saved lines and net amount before tapping **Save**. Cancel leaves the database unchanged. Use the original single-sheet export with the 11 text columns from 日期 through 类型. This reader supports the export's BIFF8 format with 512-byte sectors and up to 109 FAT sectors (about 6.8 MiB). Keep the product .xlsx import separate.

**Sales → All sales history** shows combined sales. Tap a month and then a day to open Daily sales. Existing imports appear automatically on upgrade. Each Excel sale line has an X reference and counts as one sale entry because the source lacks receipt IDs. The amount collected (实收) contributes to net sales. Imported payments appear as Unknown and never increase Cash, PayNow, Gmart or Credit. Imported returns reduce net sales on the date recorded.

The export has no receipt identifiers. Matching lines across files are skipped, keeping repeated occurrences within a file. Changed lines can count as additional sales. Use original unedited exports. The same sale recorded in both systems will count twice, so check for overlap before importing. Matching barcode aliases combine product quantities in best sellers and handovers. Importing sends no per-sale alerts and changes no stock. Open an X reference to print a marked item record, void an imported sale line or record a refund against it. A source return has no original bill link and is read-only.

## Sales trends and best sellers

In **Sales**, tap **Sales trends** or **Best sellers**. Use **Daily**, **Monthly** or **Date range** to set the period. Both dates are included. In Monthly mode, tap the month and pick any date within the month, or use the arrows. The daily breakdown shows days with recorded activity and plots net sales. A red bar indicates a negative net amount.

Best sellers rank products by **Units sold** or **Gross sales** using prices recorded on each invoice. Voids are excluded. Loose and packaged products with distinct product IDs rank separately. Refunds affect net sales on the refund date. The register records refund amounts against a bill, so product rankings are before refunds.

## Sales handover

**View sales** and the printout combine Cash, Gmart, PayNow and Credit by category and then by product. Each category shows total units and gross sales before refunds. Categories are optional for manual entry and Excel imports. A blank category defaults to General. The handover uses categories recorded on the original invoice or imported sales line. Product edits apply to future sales. The register adds a category column to its local sales index and fills older entries from invoices as needed. Payment totals show bill counts and net amounts. Voids are excluded and bill-level refunds appear separately. Loose items remain separate from packs. **View refunds** and **View voids** keep individual correction details. Each new handover prints all three sections by default. Uncheck all three for a summary only. Changing the cutoff preserves your choices for the current report.

Open **Sales**, choose the trading date and tap **Print handover**. The preview covers midnight to now for today or the full day for a previous date. **Set cutoff time** includes the entire selected minute up to the current time on the register. **Up to now** refreshes today's preview. Tap **Print report** to send the displayed figures to the configured receipt printer.

Totals are cumulative from midnight. Printing leaves the register open and does not reset totals. As in Daily sales, voids are excluded from their original sale date even if corrected later. Refunds reduce the original payment method on the date the refund was recorded. Cash excludes opening float. The printout has space for both staff to sign.

The customer display automatically shows a time-of-day greeting, highlights the newest line and cycles through longer bills five lines at a time. After payment, the thank-you screen shows the amount paid and any cash change. Both displays use native Android views. The [artwork](preview/Artwork.md) loads locally. The [animated preview](preview/CustomerDemo.gif) uses sample sales and stays outside the APK.

## Network and costs

Version 2.1 uses local SQLite. The APK is built from the minimart directory and the iMin printer library. The legacy MultiPOS cloud application in the android directory is excluded. There is no POS account, recurring licence check, per-sale billing, free-tier counter or analytics service in this build.

### Receipts and Telegram

Every sale is saved before the receipt prompt. **No, next sale** skips printing. **Print receipt** requests one copy. Reprints are available in Sales. The cash drawer signal is separate and may require the printer if the drawer plugs into it.

In **Settings → Telegram settings**, enter the bot token and one chat ID per bot. Use **+ Add Telegram bot** to add another. Enable only the bots you want and tap **Save preferences**. Remove a bot and save to delete its configuration. Leave Telegram off to stop messages even if credentials are saved. Each completed checkout triggers a message with the receipt number, local date and time, sale amount, payment method and running net sales for that day. The net excludes voided sales and subtracts refunds recorded on that day. Corrections are reflected in the next sale message. Daily closing summaries are optional. The webhook still handles sales, refunds and voids independently. Reprinting never triggers a sale notification.

Settings shows the enabled destinations. Existing preferences survive upgrades. On a fresh install both notifications are off and the built-in USB printer is selected.

- Telegram and an HTTPS webhook receive event summaries only if enabled. Use a destination you control. HTTPS redirects are disabled. Known MultiPOS and PostHog domains are explicitly rejected at configuration and delivery. A webhook operator can forward the data or charge for the service independently of the POS.
- Selecting LAN printing sends print data to 192.168.43.22 on TCP port 9100. Confirm the IP belongs to your printer. USB printing uses the iMin SDK or direct USB. No network printer discovery is requested by the register.
- Android cloud backup is disabled. Manual backup creates a local file. Network permission remains for the selected integrations.

The source and signed APK were inspected and the webhook checks were tested without live requests. Physical D4 traffic, installed system services and third-party service pricing were not verified.

## Customer screen

The register opens an Android presentation on the second display automatically. Use **Settings → Customer display → Test screen** to show a ten-second test without recording a sale. Confirm the customer sees a countdown. **Reconnect** closes the Asia Minimart window and opens a new one. If a previous POS keeps covering it, finish its active work and exit that POS first. The status shows the Android display name and resolution. If it fails, note the exact status and what appears on the rear screen.

Add an item, change quantity and clear the bill. Verify the rear screen follows each change. Long bills rotate through pages, with the newest items first. At payment the customer sees the method and total. After a saved sale the thank-you screen shows the amount paid and, for cash, cash received and change. It returns to the welcome screen after nine seconds or updates immediately for the next customer. The Android window is local and does not require an internet connection. Disconnect any extra displays or casting sessions before use.

## Cost price

The product editor accepts an optional cost in SGD to three decimal places, including for individual packets. Clearing the field removes the cost. Excel import reads 进货价, Cost or Cost Price. Choose **Update costs only** in the preview to update matching barcodes without changing selling prices or creating products. Empty cost cells leave saved values intact. Costs are included in local database backups, never on customer screens, receipts or sale notifications.

## Sell individual packets

Search for the pack and tap **••• → Create loose item from this pack**. Give it a clear name such as **Oreo - 1 packet** and enter the selling price for one packet. Choose **Save only** or **Save and add to bill**. To create an independent product, choose **Loose items → + Loose item**. Neither requires a barcode. No stock conversion is performed.

Search by the pack or single name, or use **Loose items**. Tap the gold card once per packet or use the quantity controls. The pack barcode continues to sell the entire pack. Use **•••** to edit an existing single. Products already ending in “Loose” appear in the filter automatically, including **Oreo Mini Choc Loose** from the workbook. Receipts show **Asia Minimart** and mark individual units with **[Loose]**.

## First installation on the iMin D4 505

1. Keep the existing POS installed and back up its records first. This is a separate application, package `sg.asiaminimart.pos`. It starts with an empty database. It does not read the old POS database or migrate past transactions.
2. Copy `AsiaMinimart.apk` and `商品资料.xlsx` to local Downloads on the D4 using USB. Do not copy the build directory. Open the APK in the device file manager. If Android 7 requires the Unknown sources setting, allow the installation only for this step and restore the previous setting afterwards.
3. Open **Asia Minimart** and unlock with **2580**. Check the D4’s date, time and Singapore timezone before taking sales.
4. Tap **Import Excel**, select the local workbook and check the preview. The original file should show **2,252 new products** on a fresh register. Confirm once and wait for completion.
5. Go to **Settings** and test the hardware before a live sale. Keep the old register available during testing. A physical printer, scanner and cash drawer have not been verified on this device.

## Hardware checks

- **Scanner** — Tap the scanner test field in Settings. Scan a product. The complete code should appear followed by an Enter or Tab confirmation. A keyboard-mode scanner with either suffix works at the register without tapping Search. If it types without a suffix, configure the scanner for an Enter suffix using its vendor manual. If no characters appear, check its label, connection and keyboard or USB list. A serial or vendor-only scanner may need another driver.
- **Printer** — Start with the built-in iMin D4 USB driver. Save hardware settings, allow USB access if prompted, then tap **Test print**. The test creates no sale. Check for one readable copy on 80 mm paper. If necessary, identify the printer from the old POS device settings or the printer self-test. Select the LAN route only after confirming the printer owns 192.168.43.22 and accepts raw printing on port 9100. The serial option requires write access to /dev/ttySerialPrinter and stty at 9600 baud. Do not select the scale port. Generic USB output is only for a confirmed ESC/POS printer. The current receipt format prints ASCII, so non-Latin names may show question marks.
- **Drawer** — Trace the cable. For a drawer connected to the D4 try **iMin D4 drawer** and **Open drawer**. Check iMin Diagnosis → Cash box if it fails. For an external printer-connected drawer select the printer’s documented pin. Save settings before testing. Cash sales send the drawer signal after saving the sale, even if printing is declined. The app cannot sense whether the drawer physically opened.
- **Offline test** — Disconnect internet access and keep the local printer network available if using LAN. Check login, scan, quantity, cash, change, printing and Sales. A recorded test sale stays in the audit history. Void it with reason “Register test”. Check a restart and confirm the sale is still visible.

## Daily use

Tap a product or search by name, category or barcode. Use +, −, Remove or tap the quantity for direct entry. An unknown scan opens **Add product/search product**. Add a new item or tap an existing match to attach the new code and add it to the bill. Use the three dots on a product card to edit the name, price, category or barcode list.

The importer reads the first worksheet (sheet1.xml), matching 名称, 分类, 条码 and 销售价 or Name, Category, Barcode and Price. Keep barcodes formatted as text, especially codes beginning with zero. Use separate lines, commas or semicolons for multiple codes. An existing barcode updates the product while keeping other codes. A completely different barcode creates another product unless you link it first. Conflicts cancel the whole import. Prices are final SGD amounts. No additional tax or stock changes are applied.

**Cash** calculates change. **Other payments** records PayNow, Gmart (Paywave) or Credit. Verify payment outside the app. There is no terminal processing or credit account ledger. Choose whether to print after each sale. Reprint through **Sales** if the printer fails. Never repeat a saved sale just to print.

**Sales** opens on the device’s current day. Choose a date or use the arrows. Voiding excludes a mistaken sale from its original day and preserves the reason and timestamp. Refunds reduce net revenue on the day recorded, including partial refunds. Return funds separately. Refunded sales cannot be voided. All PIN users can perform corrections and edit settings.

## Local data

The private SQLite database stores products, aliases, sales and adjustments. An unfinished bill is in memory only. Settings shows device storage and database size. Use **Export local SQLite backup** regularly and before updates. Choose local storage and keep an offline copy on a trusted drive. The export is an unencrypted SQLite file with no notification credentials. There is no in-app restore yet. Clearing app data or uninstalling removes the live database.

Telegram and webhook are independently off by default. Leave both off for local operation. Enabling either sends receipt ID, event, timestamp, method, currency and amount to that destination over HTTPS. Per-sale alerts omit product lists. Requested Telegram reports can include products and estimated profit. Notifications are best effort without replay. Check delivery status in Settings. The app requests internet permission for these options and LAN printing. Settings are private to the Android app, and the simple PIN is a shared cashier lock.

## Build and checks

Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File minimart\build.ps1` from the workspace. This is a self-contained Android variant, independent of the legacy cloud app and Gradle. The build uses the local .build directory at the repository root. Preserve **.build/register.jks** and **.build/key.txt** privately together for signed upgrades. A new key will not update the installed app. Never distribute these files.

For a fresh checkout, place JDK 17 under .build/jdk/<jdk-folder>, Android platform 35 at .build/sdk/android-35, and Windows Build Tools 35 at .build/tools/android-15. Extract android/libs/iminPrinterSDK-15_V1.3.2_2505261539.jar from [iMin’s plugin 0.7.5](https://pub.dev/packages/imin_printer/versions/0.7.5) into .build/android/libs. SDK SHA256 is BED224C7F3927F1E9AA68C957D941CDC0D27CCDF41AFEC5B10C07D4EDC9C1F57. See [iMin printer documentation](https://oss-sg.imin.sg/docs/zh/PrinterSDK.html) and [iMin’s printer plugin](https://github.com/iminsoftware/imin_printer) for hardware details. Check the vendor SDK terms before redistribution.

The test directory contains desktop-only Android database adapters. RegisterTest uses SQLite JDBC 3.42.0.0 and android-json 0.0.20131108.vaadin1 with Java assertions enabled. The workbook and register tests expect the original workbook as the first argument. These tests do not cover a physical Android installation, vendor drivers or live notification delivery.

Run `minimart/native-test/run.ps1` to repeat the native UI tests in the prepared workspace. The test runtime uses JUnit 4.13.2 and Robolectric 4.13 with Android 7.1, imported from .build/robo. It reads the original workbook from the parent of the workspace. It does not contact Telegram or a printer. Register.png, Login.png and Cash.png are native Android test renders with illustrative products. Confirm scanner, drawer, receipt output, customer screen and any enabled notifications on the D4 before switching over.
