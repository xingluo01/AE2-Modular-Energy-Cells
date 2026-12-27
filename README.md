# AE2 Modular Energy Units

An add-on for [Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2) that adds **modular energy cell blocks**. Snap them together into a solid cube and the whole cube joins the ME network as a single energy storage unit - up to 16×16×16, or start at 3×3×3 and keep expanding.

> **Status: in development, playable.** The blocks, block entities, structure detection, the energy module terminal, upgrade capacity modules with upgrade cards, the FE input face and in-game tooltips are implemented. Remaining work and the implementation order live in [`docs/TODO.md`](docs/TODO.md).

- **Loader / MC**: NeoForge 1.21.1
- **NeoForge**: 21.1.241 up to 21.2.0
- **AE2**: 19 or newer (built against 19.2.18)
- **Java**: 21

## Features

The two cap columns are **per storage module**: the whole structure's cap is the sum over its modules (`T_v = min(Σ V_j, Σ V_max_j)`, `T_in = min(T_v × f_in, Σ V_in_max_j)`), so expanding the cube or upgrading tiers really does raise the throughput. Input is capped per tick, and FE can not bypass it.

### Three storage module tiers

| Module | Base capacity A | Base rate V | Rate cap per module | Input cap per module |
| --- | ---: | ---: | ---: | ---: |
| Modular Basic Energy Unit | 200 kAE | 1 kAE/t | 16 kAE/t | 8 kAE/t |
| Modular Dense Energy Unit | 1.6 MAE | 8 kAE/t | 128 kAE/t | 64 kAE/t |
| Modular Superdense Energy Unit | 12.8 MAE | 64 kAE/t | 1024 kAE/t | 512 kAE/t |

### One cube, one battery

- A solid cube of modules and upgrade capacity modules (**tiers can be mixed**), from 3×3×3 up to 16×16×16.
- Once formed, the cube is a single energy storage on the ME network: one shared energy pool, cables from any face.
- Transfer rate is summed per storage block: `T_v = min(Σ V_j, Σ V_max_j)`. Charging is halved and capped by the summed input cap: `T_in = min(T_v × f_in, Σ V_in_max_j)`. `T_in` is enforced on the FE / external path (per tick); the AE grid injects through AE2's own `final` `injectAEPower`, which a subtype cannot throttle.
- Break any block and the structure comes apart: the GUI closes, that block's cards drop with it, and the remaining blocks fall back to standalone modules.
- Unformed (or standing alone), a single block still works as an energy cell at its own capacity.

### Upgrade capacity modules and upgrade cards

Capacity above the base values comes from **upgrade cards** stored in **Upgrade Capacity Modules** (they look like Blank Energy Units for now and are valid structure blocks; each provides **1 upgrade card slot**, and any number of them can be stacked in the cube):

- **AE2 Energy Card**: +1.6 MAE each, flat.
- **MEGA Cells Greater Energy Card**: +12.8 MAE each, flat (when MEGA Cells is installed).
- **Super Capacity Card** (this mod): multiplies the structure's base capacity by 1.0035 each, stacking.
- **Advanced Super Capacity Card** (this mod): multiplies it by 1.007 each, stacking.

Total capacity: `T = Σ A_j × 1.0035^a' × 1.007^b' + 1.6M × n_energy + 12.8M × n_greater_energy`, where `b' = min(b, s)`, `a' = min(a, s − b')` and `s` is the number of storage module blocks in the structure. Each active Super / Advanced Super Capacity Card needs one storage module to pair with (advanced cards pair first); excess cards stay in their slots but do nothing. Energy cards are not restricted by pairing.

The card is physically stored in its upgrade module and drops with it. Right-click an attached upgrade module with a card in hand to install it, or manage cards in bulk through the **Energy Module Terminal** (right-click any formed structure).

## Building

```bash
./gradlew compileJava compileClientJava   # compile main + client after edits
./gradlew build                           # full build
./gradlew runClient                       # dev client (JEI by default)
./gradlew runServer                       # dev server
./gradlew runData                         # data generation into src/generated/resources
```

On Windows the same commands ship as `run_client.bat`, `run_client_emi.bat`, `run_server.bat` and `run_data.bat` in the repo root; each adds `--no-configuration-cache` so a stale cache cannot launch the game with an old mod classpath.

## License and credits

- Licensed under **LGPL-3.0** - see [`LICENSE`](LICENSE). The license text is bundled inside the jar (`META-INF/LICENSE`).
- Built on top of [Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2) (LGPL-3.0) and [GuideME](https://github.com/AppliedEnergistics/GuideME); neither is bundled here.
- Code: the connected-border rendering in `client/render/ConnectedModuleBakedModel.java` is adapted from AE2's `appeng.client.render.crafting.CraftingCubeBakedModel` (LGPL-3.0) so that stacked modules edge exactly like AE2's crafting cubes.
- Artwork: any placeholder texture borrowed from AE2 or another mod is listed below with its source before release. Final textures are made for this project.
  - Super Capacity Card / Advanced Super Capacity Card currently reuse AE2's capacity card texture (`ae2:textures/item/card_capacity.png`) as a placeholder.

## Documentation

| File | What it covers |
| --- | --- |
| [`AGENTS.md`](AGENTS.md) | Entry point for AI agents and newcomers: documentation map and hard rules |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | How the code is organized, where things go, what to touch |
| [`docs/INTEGRATION.md`](docs/INTEGRATION.md) | For add-on and modpack authors: the registration API, the resources you have to supply, and what failures look like |
| [`docs/TODO.md`](docs/TODO.md) | Implementation order, balance table and open questions |
| [`CHANGELOG.md`](CHANGELOG.md) | Player-visible changes (writing style: `docs/CHANGELOG_STYLE.md`) |
| [`docs/PLATFORM.md`](docs/PLATFORM.md) | The store-page text (this is what goes on the CurseForge project page) |
| [`docs/RELEASE.md`](docs/RELEASE.md) | Release checklist: CurseForge project settings, upload fields, steps and pre-flight checks |