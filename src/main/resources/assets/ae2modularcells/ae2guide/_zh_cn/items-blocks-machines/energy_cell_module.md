---
navigation:
  parent: index.md
  title: 模块化能量单元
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

# 模块化能量单元

<Row gap="20">
  <ItemImage id="basic_energy_cell_module" scale="4" />
  <ItemImage id="dense_energy_cell_module" scale="4" />
  <ItemImage id="superdense_energy_cell_module" scale="4" />
</Row>

存储 ME 能量的模块方块。三个等级，容量与速率逐级递增：

* **基础**：200 kAE
* **致密**：1.6 MAE
* **超密**：12.8 MAE

## 拼成结构

<GameScene zoom="3" background="transparent">
  <ImportStructure src="../assets/assemblies/module_cube_3x3x3.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

把模块（以及升级容量模块）贴在一起摆成实心立方体，边长 3×3×3 到 16×16×16，你可以混拼等级。每块储能模块贡献自己那一等级的容量、传输速率与输入上限，结构把它们加起来。

成型后整段就是一份能量存储。模块方块的任意一面都能接进你的 ME 网络。

单独一块，或者永远摆不成立方体的一堆，都不算结构。它照样存 AE，但只能经 FE 充放：你的 ME 网络既连不上它，也取不出里面的能量。立方体成型那一刻，各块已有的存量并入结构。公式见[增益算法](../gain-algorithm.md)。

## 升级容量模块与升级卡

升级容量模块可以当结构件拼进立方体（外观沿用空白能量单元），自身不储能量、不带速率，只提供 **1 个升级卡槽**；允许多个模块堆叠。升级卡真实存放在模块里，破坏模块时随模块一起掉落。

装入方式：把升级容量模块拼进已成型结构后，手持升级卡右键该模块即可装入；也可以在模块管理终端里整批装入 / 取出。

可装的升级卡：

* **AE2 能源卡**：每张平添 1.6 MAE，不参与乘算
* **MEGA 高级能源卡**：每张平添 12.8 MAE，不参与乘算（需要装 MEGA Cells）
* **超容卡**（本模组）：每张让结构基础容量 ×1.0035，可叠加
* **高级超容卡**（本模组）：每张让结构基础容量 ×1.007，可叠加

**配对规则**：超容卡 / 高级超容卡每生效 1 张都需要 1 个储能模块配对（高级超容卡先配），超出配对名额的卡留在槽里但不生效。能源卡与高级能源卡不受此限制。

## 模块管理终端

对**已成型**的结构点右键，打开终端。

终端按分组列出：先列出「升级容量模块」组（标题行写着升级容量模块数量与 `已装升级卡：a/b`），下面按等级列出各档储能模块。每种已装升级卡占一格并显示张数，一行占满就续到下一行。右击标题图标选中这一组，之后快速移动只会放进这一组。

左侧三枚按钮：

* 打开本指南
* 切换终端样式（短 / 中等 / 长 / 最长）
* 轮换数字显示方式：字母（`12.3M`）、科学（`1.23E7`）、工程（`12.3E6`）