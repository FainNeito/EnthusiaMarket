# Market stock refresh

## Requirement and plan

A loaded shop should advertise the same unit count after startup as after a container edit. A malformed listing must leave its last saved count intact and allow the next shop to refresh. Keep the loaded-chunk guard and existing trade, pricing, payment and delivery checks.

Extract the startup counter unchanged for regression testing. Exercise legacy item storage with matching and different pickaxes and exercise malformed input. Then use the normal listing reader and stock matcher. Review the call sites and run the Market tests and shadow build.

## Scope

The server runs the refresh once on the next tick. It skips unloaded chunks. This can explain missing stock in search after startup. The ticket still needs a comparison of the player's accepted and rejected items and the point of rejection. Check enchantments, damage, repair cost, name, lore and custom data before considering any change to sale eligibility.

## Evidence and review

Based on origin/main f770dc6f including #103. Before the fix the legacy enchanted pickaxe counted as one with countStock and zero at startup. Invalid Base64 threw IllegalArgumentException before the listing reader could handle it. Both failures are in stock-legacy.xml under the job outputs.

After the fix the same tests pass, along with a new check for quantities across multiple slots in current storage. Startup delegates to ItemStackSerializer.deserialize and countStock. The loop continues on null before repo.updateStock. Container access still checks loaded chunks. No inventory writes, schema changes or changes to the sale matcher.

Gradle 9.1.0 and Java 25, offline with local Nexus and the cached Guilds API. Full test and shadowJar succeeded with 1,470 passing, 18 skipped, zero failures or errors. Skips include MariaDB and environment-dependent checks. No live client reproduction. Job folder D:/Codex/Jobs/Tests/20261222-005307-marketGUI-2609d978, isolated build in work/stock-check/build and log in outputs/stock-green.log.

Local development build only. The default 1.0.0 jar is unsuitable for deployment. Build a new approved release against current main and check the actual server inventory before staging.
