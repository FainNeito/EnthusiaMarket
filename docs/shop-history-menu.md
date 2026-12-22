# Shop history menu

Running /shop history opens a read-only chest with the latest 21 transactions. The book shows all activity, the emerald shows sales and the gold ingot shows purchases. Arrows change pages. Paper clears filters. Explicit pages, all, today and range still use chat.

Hover for the quantity, counterpart, server time and total. Click a long container entry to cycle through ten material types at a time. Counts are per container. Older rows without snapshots say so. Barter appears under All. A BUY sign means the visitor sold to the owner.

## Implementation and review

Filter by participant and direction in SQL before paging. Fetch one extra row to decide whether to enable Next. Resolve names off the server thread and discard results after close. Render new material icons with plain text, cancel inventory movement and never acknowledge sales or reconstruct traded inventory.

The first test compile failed on missing HistoryPage and historyAction. SQLite and menu tests subsequently passed, including participant isolation, tied timestamps, BUY reversal, cursor protection, filter reset and cycling through eleven materials. MockBukkit covers interaction. Live-client appearance still needs verification after a scheduled restart.
