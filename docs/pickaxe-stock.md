# Pickaxe stock

Supersedes the mixed pickaxe example in stock-explanation.md. Count fully repaired pickaxes of the same material together when their only difference is the prior-work penalty. Preserve enchantments, names, lore and custom data. Existing exact matches for damaged listings remain valid. Keep payment matching and buy orders strict.

## Implementation and review

The outgoing stock counter, startup refresh, owner report, purchase availability check and removal all use the shared stock matcher. For a full pickaxe, compare a temporary copy with the listing repair cost. The original stack travels through existing collection, delivery and rollback. No data migration or on-disk configuration change.

## Verification

Before this change the mixed inventory gave 6 accepted and 21 repair-cost exclusions, and the worked pick failed the matcher test. Five focused tests passed after the change. On local Leaf 26.3 all seven pickaxe materials matched in both directions while damage, custom data and extra Mending were rejected. Live and stored test counts both reached 27. Delivery into the test inventory retained six fresh and 21 worked picks. This exercise uses the Market classes and a placed chest, without an economy transaction or player data. The actual player's item components are unknown.
