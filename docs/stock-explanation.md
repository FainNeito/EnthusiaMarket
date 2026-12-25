# Explain shop stock

## Requirement and approach

An owner reported 6 counted picks out of 27 with the same enchantments. Equal enchantments alone do not make picks interchangeable. Keep trade eligibility, buyer delivery, pricing and inventory contents unchanged. Give owners a way to identify differences without sharing item data or needing access to server files.

Point at your own sell or trade sign within six blocks and use `/shop stock`. The report reads the loaded container once and shows matching units, units per trade and complete bundles. A single chest can serve multiple listings, so use a sign. The command requires the existing shop use permission and exact listing ownership. Admin and buy listings are outside its scope. It does not predict whether payment, inventory space, frozen status or other requirements permit a purchase.

## Review

Use the outgoing sale matcher for each item of the advertised material. For a rejected item report just the first observed difference in durability, enchantments or prior anvil work. Remaining differences are grouped as other. Ignore unrelated materials. Do not print raw custom data, calculate a new price or modify a template. Read the current container rather than cached stock. No timer or transaction path calls this diagnostic.

## Evidence

Base fe44180a. The initial count-only implementation failed the 21 repair-cost exclusions and the separate damage and enchantment cases. The four focused tests now cover those cases, unit versus bundle counts, owner checks and the command reading a real MockBukkit chest. On local Leaf 26.3 the packaged calculation reported 27 matches, then 6 matches and 21 different repair costs after changing just that value. Separate deliveries kept each group intact. The probe exercised the report classes and a placed chest. Command routing was tested via direct method calls only. The actual player's item metadata is unknown.

Gradle 9.1.0, Java 25, offline local Nexus and Guilds 3.0.70. A test-only init script put resolved Gson 2.14.0 before an outdated copy embedded in Geyser. Development build only. Do not deploy the default 1.0.0 jar.

Full suite and shadowJar succeeded. 1,474 passed, 18 skipped, zero failures or errors. Verified jar integrity, report class, command permission and all seven English messages.
