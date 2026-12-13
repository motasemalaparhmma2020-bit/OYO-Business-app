# OYO design references — recovered batch 01

These are **recovered original candidate images**, not a new design or a certification of the final approved version. Duplicate packs existed in the project. The exact original PNG files were inspected and packaged for local upload; this index does not claim that the PNGs are already in GitHub.

| Reference | Target directory | Screen |
|---|---|---|
| OYO_006_POS.png | commercial/pos | Mobile product catalog |
| OYO_007_Product_Search.png | commercial/pos | Product and barcode search |
| OYO_008_Sales_Cart.png | commercial/pos | Cart |
| OYO_009_Payment.png | commercial/pos | Customer/payment |
| OYO_010_Receipt.png | commercial/pos | Sale receipt |
| OYO_011_Units.png | commercial/pos | Units and quantities |
| OYO_012_Discounts.png | commercial/pos | Discounts and free items |
| OYO_013_Held_Sales.png | commercial/pos | Held sales |
| OYO_014_Split_Payment.png | commercial/pos | Split payment |
| OYO_015_Shift_Close.png | commercial/pos | Shift close |
| OYO_031_Inventory_Dashboard.png | commercial/inventory | Inventory |
| OYO_032_Products_List.png | commercial/inventory | Product list |
| OYO_033_Add_Product.png | commercial/inventory | Add product |
| OYO_034_Product_Details.png | commercial/inventory | Product details |
| OYO_035_Barcode_Scanner.png | commercial/inventory | Barcode scanner |

## Design contract
- Arabic RTL, primary #1677FF, background #F5F7FA, text #1F2937, white cards.
- Use the original OYO logo and IBM Plex Sans Arabic when the approved assets are provided.
- Mobile-first layouts, compact cards, semantic financial colors only.
- No dummy buttons, seeded balances or fake customer/product data.
- Do not substitute generated mockups for implemented Compose screens.
- Match the approved PNGs visually and verify at phone viewport size.

## Implementation status
- Mobile POS in `MobilePosScreen.kt`: initial functional flow inspired by 006–010, not pixel-perfect. Product photography, barcode camera, print/share, multiple units, free items, held carts, wallets and shift close are not implemented by this change.
- Inventory references 031–035: initial mobile dashboard, searchable/filterable product list, add/edit form, details and invoice movements, and manual barcode lookup are now implemented in `MobileInventoryScreen.kt`. Camera scanning, photos, minimum-stock thresholds, multiple warehouses, counts and transfers remain pending. This is not pixel-perfect and still needs Android/Web tests.
- Personal, OYO Connect, OYO Nearby and branding references: pending recovery/approval.
- The existing wide POS layout remains unchanged.

## Upload
Extract the supplied `OYO-Design-References-V01.zip` into the repository root, preserving paths. It contains original PNGs and `recovered-manifest.csv` with SHA-256 checksums. Check the originals against the approved local versions before marking them final. Commit only the design-references directory, on kotlin-multiplatform, after a fast-forward pull. Do not force push.

## Expanded recovery batch
71 original numbered PNG candidate files (006–135, with gaps) were recovered into OYO-Design-References-Recovered-71.zip. They are organized by commercial module, personal and OYO Connect with a checksum manifest. The archive is delivered separately; the image bytes are not yet committed here. The user/local agent must upload the extracted design-references tree after verifying approved versions. Do not treat the number range as a complete set or all candidate images as final approvals.
