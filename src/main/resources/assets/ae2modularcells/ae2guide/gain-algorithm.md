---
navigation:
  parent: index.md
  title: Gain Algorithm
  icon: superdense_energy_cell_module
  position: 3
item_ids:
- ae2modularcells:basic_energy_cell_module
- ae2modularcells:dense_energy_cell_module
- ae2modularcells:superdense_energy_cell_module
- ae2modularcells:upgrade_capacity_module
- ae2modularcells:super_capacity_card
- ae2modularcells:advanced_super_capacity_card
categories:
- devices
---

# Gain Algorithm

Capacity and transfer rate are computed on the spot from how many storage modules and upgrade capacity modules the structure holds, and which upgrade cards are installed.

## Structure total capacity

```
T = Σ A_j × 1.0035^a' × 1.007^b' + 1,600,000 × n_energy + 12,800,000 × n_greater_energy
```

* `Σ A_j`: the sum of the base capacities of all **storage modules** in the structure (each at its own tier).
* `a` / `b`: the numbers of **Super Capacity Cards** / **Advanced Super Capacity Cards** installed in upgrade capacity modules.
* `b' = min(b, s)`, `a' = min(a, s − b')`, where `s` is the number of storage module blocks in the structure. Each super capacity card needs one storage module to pair with (advanced cards pair first); cards beyond the available pairs stay in their slots but do not multiply anything.
* `n_energy` / `n_greater_energy`: numbers of AE2 Energy Cards (+1.6 MAE each) and MEGA Greater Energy Cards (+12.8 MAE each). They add flat AE, never multiply, and do not use pairing slots.

Upgrade capacity modules only provide upgrade card slots; they contribute no base capacity or rate. Each module has 1 slot and any number of modules may be stacked.

## Structure rate

| Structure total | Expression | Meaning |
|---|---|---|
| Rate `T_v` | `min(Σ V_j, Σ V_max_j)` | Sum of the storage modules' base rates, clamped by the sum of the per-block caps |
| Input `T_in` | `min(T_v × f_in, Σ V_in_max_j)` | Charging is tighter than discharging |

With mixed tiers, `V_max` and `V_in_max` are summed per block as well.

## Parameters

| Parameter | Value | Effect |
|---|---|---|
| Super Capacity Card | ×1.0035 each | Multiplies `Σ A_j` |
| Advanced Super Capacity Card | ×1.007 each | Multiplies `Σ A_j`, pairs first |
| Energy Card | +1.6 MAE each | Flat AE |
| Greater Energy Card | +12.8 MAE each | Flat AE |
| f_in | 0.5 | Charging is halved; configurable |

## Tier base values

| Tier | A base capacity | V base rate | V_max per block | V_in_max per block |
|---|---|---|---|---|
| Basic | 200 kAE | 1 000 AE/t | 16 000 | 8 000 |
| Dense | 1.6 MAE | 8 000 AE/t | 128 000 | 64 000 |
| Superdense | 12.8 MAE | 64 000 AE/t | 1 024 000 | 512 000 |

## Filled reference

Take a 16×16×16 build with 2048 storage modules and 2048 upgrade capacity modules, one card per upgrade slot. Here `s = 2048`, so all 2048 super cards apply: `1.0035^2048 ≈ 1281`; all 2048 advanced super cards apply: `1.007^2048 ≈ 1,600,869`.

| Storage tier | 2048 Super Capacity Cards | 2048 Advanced Super Capacity Cards |
|---|---|---|
| Basic | 524.7 GAE | 655.7 TAE |
| Dense | 4.20 TAE | 5.25 PAE |
| Superdense | 33.6 TAE | 42.0 PAE |

Note: upgrade capacity modules add no capacity themselves. Replacing a storage module with an upgrade module lowers both `Σ A_j` and `s`, so in small cubes (such as 3×3×3) filling everything with storage modules is often better than installing cards. Find your own balance.