# ReceiptLedger

> **Private, offline-first Android receipt scanner & smart shopping list powered by on-device ML Kit Text Recognition.**

![Android](https://img.shields.io/badge/Platform-Android%20(minSdk%2024%20%7C%20targetSdk%2036)-34E89E?style=flat-square&logo=android&logoColor=032114)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20M3-1B212B?style=flat-square&logo=jetpackcompose&logoColor=34E89E)
![ML Kit](https://img.shields.io/badge/On--Device%20AI-ML%20Kit%20OCR-1B212B?style=flat-square&logo=google&logoColor=FFC857)
![Room](https://img.shields.io/badge/Storage-Room%20SQLite%20(100%25%20Offline)-1B212B?style=flat-square)

---

## Overview

**ReceiptLedger** turns messy thermal paper receipts into a clean, searchable local price book and an auto-totaling shopping list—without accounts, cloud uploads, or internet access.

Snap a photo of a receipt (or pick an image from your gallery), let on-device ML Kit extract the store name, purchase date, items, prices, and total, give cryptic store codes human-friendly names, and build your next shopping trip using prices from your most recent purchases.

---

## Key Features

- **On-Device ML Kit Receipt Extraction**
  - Uses the bundled `com.google.mlkit:text-recognition` model so OCR works instantaneously offline.
  - Clusters detected text lines by vertical bounding-box coordinates (`centerY` row grouping) to accurately reunite left-column item descriptions with right-column prices across two-column thermal layouts.
  - Extracts **Store Name**, **Purchase Date**, **Line Items & Prices**, and **Total Amount**, filtering out tax/subtotal/payment lines automatically.
- **Per-Store Friendly Name Memory**
  - Receipt abbreviations like `ORG BNN 4011` or `HVY WHP CRM 16OZ` can be renamed to friendly names (`Organic Bananas`, `Heavy Whipping Cream`).
  - Aliases are saved per normalized store name (`(normalizedStoreName, normalizedRawText) -> friendlyName`) and **automatically pre-filled** (`Auto-matched`) the next time you scan a receipt from that store.
- **Active Shopping List with Live Top Total**
  - Build a single active shopping list by picking products learned from previous receipts.
  - A pinned **Estimated Trip Total** card at the top automatically calculates the full trip cost, remaining cost, and in-cart total in real time using the **most recent price** recorded for each product across your receipt history.
  - Supports quantity adjustments (`+` / `-`), one-tap check-off, clearing checked items, and resetting the list.
- **Receipt History & Product Price Book**
  - Browse saved receipts chronologically, inspect raw OCR text alongside friendly names, edit any metadata or line item, and view every learned product with its latest price, store, and purchase count.
- **High-Contrast Dark Theme**
  - Built dark-first with an obsidian canvas (`#090B0E`), crisp borders (`#344052`), tabular monospace pricing (`JetBrains Mono`), geometric display numerals (`Space Grotesk`), and high-luminance emerald (`#34E89E`) and amber (`#FFC857`) accents.

---

## Architecture & Tech Stack

```
┌──────────────────────────────────────────────────────────────────────┐
│                         Jetpack Compose UI                           │
│  ┌───────────────┐  ┌───────────────┐  ┌───────────────┐  ┌────────┐ │
│  │ Shopping List │  │   Receipts    │  │   Products    │  │Scanner │ │
│  │   (Live Sum)  │  │ History/Detail│  │ Catalog/Prices│  │Review  │ │
│  └───────┬───────┘  └───────┬───────┘  └───────┬───────┘  └───┬────┘ │
└──────────┼──────────────────┼──────────────────┼──────────────┼──────┘
           │                  │                  │              │
           ▼                  ▼                  ▼              ▼
┌──────────────────────────────────────────────────────────────────────┐
│                      MVVM ViewModels & StateFlow                     │
│  ShoppingListViewModel   ReceiptsViewModel   ScanReceiptViewModel    │
└──────────────────┬──────────────────┬───────────────────┬────────────┘
                   │                  │                   │
                   ▼                  │                   ▼
┌─────────────────────────────────┐   │   ┌────────────────────────────┐
│       ReceiptRepository         │◄──┘   │  On-Device Receipt Engine  │
│  - Reactive Flows from DAOs     │       │  - CameraX / Photo Picker  │
│  - Per-store alias resolution   │       │  - ML Kit TextRecognizer   │
│  - Latest price aggregation     │       │  - Bounding-Box Row Parser │
└──────────────────┬──────────────┘       └────────────────────────────┘
                   │
                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                     Room Local SQLite Database                       │
│  ┌───────────┐  ┌──────────────┐  ┌───────────────┐  ┌────────────┐  │
│  │  receipts │  │receipt_items │  │product_aliases│  │list_items  │  │
│  └───────────┘  └──────────────┘  └───────────────┘  └────────────┘  │
└──────────────────────────────────────────────────────────────────────┘
```

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin |
| **UI & Navigation** | Jetpack Compose, Material Design 3, Type-Safe Navigation Compose (`kotlinx.serialization`) |
| **Camera & Media** | CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`), Android Photo Picker (`PickVisualMedia`) |
| **On-Device AI** | Google ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`, bundled offline model) |
| **Local Persistence** | Room SQLite (`room-runtime`, `room-ktx`, KSP compiler) |
| **Async & State** | Kotlin Coroutines & `StateFlow` / `collectAsStateWithLifecycle` |
| **Typography** | Bundled local Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) |

---

## Local Data Model

All amounts are stored as integer **cents** (`Long`) to prevent floating-point rounding errors.

- **`receipts`**: Store name (raw + normalized), purchase date timestamp, total amount in cents, creation timestamp.
- **`receipt_items`**: Foreign-keyed to `receipts` (`CASCADE` delete); stores raw OCR text, normalized raw text, friendly name, normalized product key, price in cents, and line order.
- **`product_aliases`**: Composite primary key `(normalizedStoreName, normalizedRawText)` mapping cryptic merchant line items to user-assigned friendly names.
- **`shopping_list_items`**: Active shopping list items linked by `productKey` with quantity and `isChecked` status, dynamically joined against the latest price per product from `receipt_items` + `receipts`.

---

## Privacy & Permissions

- **100% Offline & Private**: No `INTERNET` permission is declared; all OCR inference and database storage stay strictly on your device.
- **Minimal Permissions**:
  - `CAMERA` is declared with `android:required="false"` and requested at runtime only when opening the live scanner.
  - Choosing an existing photo uses the zero-permission Android **Photo Picker** (`PickVisualMedia`)—no broad storage or media permissions are requested.

---

## Building & Running

### Prerequisites

- **JDK 21** (matching the Gradle JVM toolchain)
- **Android SDK** with `compileSdk = 36` (`minSdk = 24`, `targetSdk = 36`)
- **Gradle Wrapper** (included: `gradlew` for macOS/Linux, `gradlew.bat` for Windows, pinned to **Gradle 9.3.1**)

### Build Commands

#### macOS / Linux

```bash
# Verify Gradle wrapper
./gradlew --version

# Build the debug APK
./gradlew assembleDebug

# Install directly onto a connected device or running emulator
./gradlew installDebug

# Run local JVM unit tests (OCR parser & repository logic)
./gradlew :app:testDebugUnitTest --tests com.example.ReceiptTextParserTest --tests com.example.ReceiptRepositoryTest --tests com.example.ExampleUnitTest
```

#### Windows (PowerShell / Command Prompt)

```bat
gradlew.bat assembleDebug
gradlew.bat installDebug
gradlew.bat :app:testDebugUnitTest --tests com.example.ReceiptTextParserTest --tests com.example.ReceiptRepositoryTest --tests com.example.ExampleUnitTest
```

Built debug APKs are output to:
```
app/build/outputs/apk/debug/app-debug.apk
```

---

## Project Structure

```text
├── app/
│   ├── build.gradle.kts              # App Gradle configuration & dependencies
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Optional camera feature & runtime CAMERA permission
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt   # Edge-to-edge host, adaptive NavRail/NavBar & NavHost
│       │   │   ├── data/
│       │   │   │   ├── local/        # Room AppDatabase, Entities, ReceiptDao
│       │   │   │   ├── model/        # Domain projections & UI summary models
│       │   │   │   ├── repository/   # ReceiptRepository (aliases, latest prices, list)
│       │   │   │   └── util/         # Normalization, currency & date formatters
│       │   │   ├── ocr/
│       │   │   │   ├── MlKitReceiptScanner.kt  # Bundled ML Kit TextRecognition wrapper
│       │   │   │   └── ReceiptTextParser.kt    # Bounding-box row clustering & parser
│       │   │   └── ui/
│       │   │       ├── navigation/   # Type-safe @Serializable routes
│       │   │       ├── screens/      # ShoppingList, ScanReceipt, Receipts, Detail, Products
│       │   │       ├── theme/        # High-contrast dark Color, Typography & Theme
│       │   │       └── viewmodel/    # StateFlow ViewModels & Factory
│       │   └── res/                  # Adaptive launcher icon, bundled TTF fonts, drawables
│       └── test/java/com/example/    # Unit tests for OCR parser & repository pricing
├── gradle/
│   ├── libs.versions.toml            # Centralized version catalog
│   └── wrapper/                      # Gradle 9.3.1 wrapper jar & properties
├── gradlew                           # POSIX Gradle wrapper script
├── gradlew.bat                       # Windows Gradle wrapper script
└── settings.gradle.kts
```
