---
navigation:
  parent: index.md
  title: Modular Energy Unit
  icon: basic_energy_cell_module
  position: 1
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

# Modular Energy Unit

<Row gap="20">
  <ItemImage id="basic_energy_cell_module" scale="4" />
  <ItemImage id="dense_energy_cell_module" scale="4" />
  <ItemImage id="superdense_energy_cell_module" scale="4" />
</Row>

Modules that store ME energy. Three tiers, each with more capacity and rate than the last:

* **Basic**: 200 kAE
* **Dense**: 1.6 MAE
* **Superdense**: 12.8 MAE

## Forming a structure

<GameScene zoom="3" background="transparent">
  <ImportStructure src="../assets/assemblies/module_cube_3x3x3.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

Place modules (and upgrade capacity modules) against each other to build a solid cube, from 3×3×3 up to 16×16×16. You can mix tiers. Every storage module contributes the capacity and transfer rate cap of its own tier, and the structure sums them; modules no longer provide a per-block input cap.

Once formed, the cube is one energy storage. Connect it to your ME network on any face of a module block.

A lone module, or a cluster that never forms a cube, is not a structure. It still stores AE, but only through FE — your ME network can neither connect to it nor draw from it. When the cube forms, whatever the blocks already hold joins the structure. See the [Gain Algorithm](../gain-algorithm.md) for the formulas.

## Upgrade Capacity Module and upgrade cards

An Upgrade Capacity Module can be placed as a structure block (it has its own orange base texture and formed light overlay). It stores no energy and provides no rate — only **1 upgrade card slot**. Any number of these modules may be stacked. The card is physically stored inside the module and drops with it when broken.

To install: form the structure, then right-click the upgrade module while holding an upgrade card; or insert / extract in bulk through the Energy Module Terminal.

Accepted upgrade cards:

* **AE2 Energy Card**: +1.6 MAE each, flat
* **MEGA Greater Energy Card**: +12.8 MAE each, flat (requires MEGA Cells)
* **Super Capacity Card** (this mod): multiplies the structure's base capacity by 1.0035 each, stacking
* **Greater Super Capacity Card** (this mod): multiplies it by 1.007 each, stacking

**Pairing rule**: every active Super / Greater Super Capacity Card needs one storage module to pair with (greater cards pair first). Cards beyond the available pairs remain in their slots but do not apply. Energy cards are not restricted by pairing.

## Energy module terminal

Right-click a **formed** structure to open the terminal.

The terminal is a compact 176×168 panel: storage and input rate bars on top, the player inventory below, and a 4-slot AE standard upgrade column on the right. Each of the four card types takes one slot with its real count; the total installable count is set by the number of Upgrade Capacity Modules in the structure (1 module = 1 card).

The two buttons on the left:

* open this guide
* cycle the number display: letter (`12.3M`), scientific (`1.23E7`), engineering (`12.3E6`)