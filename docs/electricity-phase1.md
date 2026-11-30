# Yugen electrical Phase 1: behavior and test plan

## Electrical rules

- Power is production and demand measured in **power/s** (not stored charge)
- Impelles is the electrical potential of a network, measured in **Imp**
- Every Yugen electrical building is isolated from vanilla `PowerGraph`
- Node connections are explicit, limited to 10 per node, and constrained to the Yugen block types, same team, and 6-tile node range
- A node only connects and transmits; it never generates Impelles or power
- Compatible active generators (identical Impelles) contribute their configured power to one network
- The first active source at the lowest tile position supplies the initial Impelles; while that potential is supported by any active source, it remains unchanged
- Attempted links between two *currently energized networks* at different Impelles are rejected
- If a source changes its own potential to disagree with a powered network, its output is excluded instead of changing the network
- A consumer whose Impelles are outside its accepted range does not reserve power and safely stops
- A consumer that cannot craft due to missing materials or full outputs does not reserve electrical power
- All electrically eligible active consumers must fit within aggregate production or all electrically eligible consumers stop
- Network membership is cached; the network is rebuilt on a topology event and solved once before building update per game tick
- Custom source settings and node link coordinates persist through building serialization; graph objects are rebuilt, never saved directly

## Manual test scenarios

Use a sandbox world, preferably with waves disabled. Build a Yugen Power Source, a Yugen Power Node, and a Yugen Silicon Smelter. Select the node and click both endpoints to link them. Supply the smelter with coal and sand. Observe the smelter's status bar and actual silicon production.

| # | Configuration | Expected result |
|---|---|---|
| 1 | 1000 power/s, 12 Imp | smelter runs |
| 2 | 30 power/s, 12 Imp | smelter runs |
| 3 | 15 power/s, 12 Imp | insufficient power, no production |
| 4 | 1000 power/s, 3 Imp | undervoltage, no production |
| 5 | 1000 power/s, 35 Imp | overvoltage, no production |
| 6 | change 35 Imp back to 12 Imp | resumes from saved progress |
| 7 | unlink node from smelter | stops |
| 8 | reconnect node to smelter | resumes |
| 9 | connect two sources with 12 Imp each | their outputs add |
| 10 | try joining two energized groups at different Imp | link is rejected |
| 11 | two consumers with combined demand exceeding supply | both pause consistently |
| 12 | save and reload world | settings, links, and supply restore |
| 13 | place vanilla source, node, battery, smelter separately | vanilla electricity still works |

Additional regression cases:

- Disable and re-enable the source
- Set source power to zero
- Change source Impelles with two sources already connected
- Replace or deconstruct a node, source, or smelter
- Split a network by deleting its only bridging node
- Merge two compatible networks after placement
- Save and load with a connected network that includes more than one node
- Place a Yugen node next to a vanilla node and ensure no power transfer
- Verify a source cannot be configured outside the limits or with nonnumeric inputs
- Test on a dedicated multiplayer server and check clients agree on settings and operation

## Validation limitations

Compiling verifies Java API compatibility and JAR generation, **not** that graphical interactions, item routing, all network edge cases, save/load or dedicated multiplayer work. Record each scenario as passed only after testing that behavior in-game.

No converters, resistive losses, storage, explosions, or electricity-related damage are implemented.
