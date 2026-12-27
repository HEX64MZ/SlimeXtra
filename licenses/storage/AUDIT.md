# Paper9 code audit

Scope: every plugin source file, related SlimefunUnited placement/break/cargo/menu code, compilation, API member linkage and offline behavioral regression tests. Latest successful offline run: 3,411 checks.

## Correctness fixes

- Reject incompatible input/cargo while the old type still occupies the physical output, even when the reserve is empty. Count real buffers in totals, including recovery of previously mixed states.
- Reject negative, malformed and overflowing counts, invalid capacities, missing item samples, unknown sample formats and impossible break quantities without silently resetting or consuming contents.
- Reconstruct a missing capacity value from the base capacity and installed legacy upgrades.
- Plan and validate all drops before changing the reserve or physical inventory. Cancel unsafe player breaks explicitly: Slimefun otherwise catches handler errors and can still remove the block data.
- Normalize legacy sample metadata only on copies while breaking. Slimefun marks block data pending-remove before the callback and ignores format-flag writes; relying on those writes could strip genuine trailing empty lore twice.
- Preserve Creative-mode contents independently of Slimefun's creative block-drop filter. Partial spawn failure removes already spawned payload entities and cancels the break while retaining inventory data.
- Cancel removed-tier placement using SlimefunBlockPlaceEvent before database creation, preventing ghost records left by a late BlockPlaceHandler cancellation.
- Recheck biometric access on clicks and drags; immediately close unauthorized viewers when installing protection. Reject transfers to locked/removed menus.
- Keep shift-click routing confined to input, protect virtual samples against drag/double-click, retain source remainders on partial transfers and preserve custom metadata.
- Apply a configurable per-break drop burst limit before allocating the drop list. Over-limit explosions preserve the barrel too.

## Performance changes

- Reuse status items while count/capacity is unchanged. Skip item cloning and output writes for full output stacks.
- Compare plain templates directly for matching instead of cloning them repeatedly.
- Cache rendered item identity/name/count formats; update panel stacks, text and title transformations only when they change.
- Index displays by source and panel chunk so one chunk unload does not scan all barrels.
- Never force-load neighboring chunks for a front panel. Handle entity loads/unloads and world unloads, preserve tracked panels during entity-load cleanup, and clean partial panel spawns.
- Remove global dropped-item pickup/merge/despawn listeners now that panels are display entities; clean old dropped holograms when entities load instead.
- Add a configurable display tracking range multiplier to reduce distant panel traffic.

## Verification

- Deterministic item-conservation checks across all legacy capacities and a 750-step mixed manual/cargo/partial-withdrawal sequence, tracking each custom item identity separately.
- Original 64/65/66/130 shift-click loss reproduction, fixed routing and full 256-item recovery.
- Custom items, unstackable items, genuine trailing empty lore, normalized old markers, pending-remove write suppression, full/partial buffers and upgrade refunds.
- Biometric access changes, UUID cards, removed-tier pre-placement events, stale locked menus, invalid data, Creative drops and partial-spawn rollback.
- Four face directions, fixed flat transforms, larger labels, entity reuse, tracked/orphan entity loading, chunk-boundary unloading, world cleanup and partial panel-spawn failure.
- 100 idle storage updates: no item-stack clones, no status-item construction and no slot writes.
- 100 idle panel updates: no item-stack clones, no item-stack writes and no label/title writes.

These are operation-count checks under fixtures, not live TPS or latency benchmarks. Test logs are included under `target/` in the source ZIP. The current build has not been run on a live Paper server here; bootstrap is blocked by the missing vanilla server cache and denied downloads. Third-party event-ordering/protection plugins and real restart/database behavior still need server validation. Existing Slimefun data is neither relocated nor duplicated.
