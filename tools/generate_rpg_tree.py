#!/usr/bin/env python3
"""Generates the unified Path-of-Exile-like FreestyleRPG skill tree.

The tree combines the old English/Deutsch learning passives, the Iron's Spells magic
passives (mana, cooldown, spell power, school powers, resistances) and RPG combat/survival
stats into one large Pufferfish's Skills category: ``freestyle``.

Run from the repository root:
  python3 tools/generate_rpg_tree.py
"""

from __future__ import annotations

import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "micro-pack" / "overrides" / "config" / "puffish_skills" / "categories" / "freestyle"

# ---------------------------------------------------------------------------
# Attribute helpers
# ---------------------------------------------------------------------------

def attr(attribute: str, value: float, operation: str = "addition") -> dict:
    return {
        "type": "puffish_skills:attribute",
        "data": {
            "attribute": attribute,
            "value": value,
            "operation": operation,
        },
    }


def reward_text(attribute: str, value: float, operation: str) -> str:
    name = attribute.split(":")[-1].replace("_", " ")
    if operation == "addition" and not (
        name
        in {
            "spell power",
            "mana regen",
            "cooldown reduction",
            "cast time reduction",
            "spell resist",
        }
        or name.endswith(" spell power")
        or name.endswith(" magic resist")
    ):
        number = f"{value:g}"
        return f"+{number} {name}"
    if "resist" in name or "resistance" in name:
        # Resistances are additive fractions in Pufferfish/Iron's; show them as percentages.
        return f"+{round(value * 100):g}% {name}"
    # Multiplicative stat fractions (spell power, healing, mining speed, etc.).
    return f"+{round(value * 100):g}% {name}"


def combined_description(rewards: list[dict]) -> str:
    parts = []
    for r in rewards:
        if r.get("type") == "puffish_skills:attribute":
            data = r["data"]
            parts.append(reward_text(data["attribute"], data["value"], data["operation"]))
    return " · ".join(parts)


def stat_pool(
    stats: list[tuple[str, float, str]],
) -> list[dict]:
    return [attr(a, v, op) for a, v, op in stats]


class TreeBuilder:
    def __init__(self) -> None:
        self.definitions: dict[str, dict] = {}
        self.skills: dict[str, dict] = {}
        self.edges: set[frozenset[str]] = set()
        self.node_pos: dict[str, tuple[int, int]] = {}

    def add_definition(
        self,
        def_id: str,
        title: str,
        desc: str,
        cost: int,
        rewards: list[dict],
        icon: str,
        frame: str | None = None,
    ) -> str:
        definition = {
            "title": title,
            "description": desc,
            "cost": cost,
            "icon": {"type": "item", "data": {"item": icon}},
            "rewards": rewards,
        }
        if frame is not None:
            definition["frame"] = {
                "type": "advancement",
                "data": {"frame": frame},
            }
        self.definitions[def_id] = definition
        return def_id

    def add_node(
        self,
        node_id: str,
        def_id: str,
        x: int,
        y: int,
        root: bool = False,
    ) -> None:
        entry = {"definition": def_id, "x": int(x), "y": int(y)}
        if root:
            entry["root"] = True
        self.skills[node_id] = entry
        self.node_pos[node_id] = (int(x), int(y))

    def connect(self, a: str, b: str) -> None:
        if a == b:
            raise ValueError("self connection")
        edge = frozenset((a, b))
        if edge not in self.edges:
            self.edges.add(edge)

    def edge_list(self) -> list[list[str]]:
        out = []
        for edge in sorted(self.edges, key=lambda e: tuple(sorted(e))):
            a, b = sorted(edge)
            out.append([a, b])
        return out


def polar(angle_deg: float, radius: float) -> tuple[int, int]:
    rad = math.radians(angle_deg)
    x = round(math.cos(rad) * radius / 16) * 16
    y = round(math.sin(rad) * radius / 16) * 32
    return int(x), int(y)


def add_polar_node(
    tree: TreeBuilder,
    node_id: str,
    def_id: str,
    origin: tuple[int, int],
    angle_deg: float,
    radius: float,
) -> tuple[int, int]:
    dx, dy = polar(angle_deg, radius)
    x, y = origin[0] + dx, origin[1] + dy
    tree.add_node(node_id, def_id, x, y)
    return (x, y)


# ---------------------------------------------------------------------------
# Cluster builder (PoE-like wheel: 6-node ring + notable + keystone)
# ---------------------------------------------------------------------------

CLUSTER_SPECS = {
    # English — IELTS Guild
    "en_speech": {
        "branch": "en",
        "offset": -26,
        "title": "Speech",
        "icon": "minecraft:bell",
        "notable": ("Golden Tongue", "minecraft:emerald"),
        "keystone": ("Voice of Command", "minecraft:nether_star"),
        "small_stats": [
            ("puffish_attributes:sprinting_speed", 0.03, "multiply_total"),
            ("generic.max_health", 1, "addition"),
            ("irons_spellbooks:spell_power", 0.01, "addition"),
        ],
        "notable_rewards": [
            ("puffish_attributes:sprinting_speed", 0.05, "multiply_total"),
            ("generic.max_health", 2, "addition"),
            ("irons_spellbooks:spell_power", 0.03, "addition"),
        ],
        "keystone_rewards": [
            ("irons_spellbooks:spell_power", 0.10, "addition"),
            ("generic.max_health", 4, "addition"),
            ("puffish_attributes:sprinting_speed", 0.05, "multiply_total"),
        ],
    },
    "en_writing": {
        "branch": "en",
        "offset": 0,
        "title": "Writing",
        "icon": "minecraft:writable_book",
        "notable": ("Master Scribe", "minecraft:book"),
        "keystone": ("Grand Archivist", "irons_spellbooks:gold_spell_book"),
        "small_stats": [
            ("puffish_attributes:mining_speed", 0.04, "multiply_total"),
            ("generic.armor", 1, "addition"),
            ("irons_spellbooks:max_mana", 5, "addition"),
        ],
        "notable_rewards": [
            ("puffish_attributes:mining_speed", 0.08, "multiply_total"),
            ("generic.armor", 2, "addition"),
            ("irons_spellbooks:max_mana", 15, "addition"),
        ],
        "keystone_rewards": [
            ("irons_spellbooks:mana_regen", 0.08, "addition"),
            ("irons_spellbooks:cooldown_reduction", 0.10, "addition"),
            ("irons_spellbooks:max_mana", 25, "addition"),
        ],
    },
    "en_reading": {
        "branch": "en",
        "offset": 26,
        "title": "Reading",
        "icon": "minecraft:spyglass",
        "notable": ("Scholar's Insight", "minecraft:enchanted_book"),
        "keystone": ("Enlightened Mind", "minecraft:experience_bottle"),
        "small_stats": [
            ("generic.luck", 1, "addition"),
            ("generic.movement_speed", 0.03, "multiply_base"),
            ("puffish_attributes:experience", 0.04, "multiply_total"),
        ],
        "notable_rewards": [
            ("generic.luck", 2, "addition"),
            ("generic.movement_speed", 0.06, "multiply_base"),
            ("puffish_attributes:experience", 0.08, "multiply_total"),
        ],
        "keystone_rewards": [
            ("puffish_attributes:experience", 0.15, "multiply_total"),
            ("generic.armor", 3, "addition"),
            ("generic.movement_speed", 0.06, "multiply_base"),
        ],
    },
    # Deutsch — Lernpfad
    "de_artikel": {
        "branch": "de",
        "offset": -26,
        "title": "Artikel",
        "icon": "minecraft:name_tag",
        "notable": ("Artikel-Meister", "minecraft:golden_apple"),
        "keystone": ("Meister der Sprache", "minecraft:book"),
        "small_stats": [
            ("generic.max_health", 1, "addition"),
            ("puffish_attributes:healing", 0.03, "multiply_total"),
            ("generic.movement_speed", 0.02, "multiply_base"),
        ],
        "notable_rewards": [
            ("generic.max_health", 4, "addition"),
            ("puffish_attributes:healing", 0.08, "multiply_total"),
            ("generic.movement_speed", 0.04, "multiply_base"),
        ],
        "keystone_rewards": [
            ("puffish_attributes:healing", 0.15, "multiply_total"),
            ("irons_spellbooks:cooldown_reduction", 0.10, "addition"),
            ("generic.max_health", 4, "addition"),
        ],
    },
    "de_faelle": {
        "branch": "de",
        "offset": 0,
        "title": "Fälle",
        "icon": "minecraft:shield",
        "notable": ("Kasus-Meister", "minecraft:iron_chestplate"),
        "keystone": ("Königliche Salve", "minecraft:bow"),
        "small_stats": [
            ("generic.armor", 1, "addition"),
            ("puffish_attributes:ranged_damage", 0.04, "multiply_total"),
            ("generic.armor_toughness", 1, "addition"),
        ],
        "notable_rewards": [
            ("generic.armor", 2, "addition"),
            ("puffish_attributes:ranged_damage", 0.08, "multiply_total"),
            ("generic.armor_toughness", 2, "addition"),
        ],
        "keystone_rewards": [
            ("puffish_attributes:ranged_damage", 0.20, "multiply_total"),
            ("generic.movement_speed", 0.05, "multiply_base"),
            ("generic.armor", 2, "addition"),
        ],
    },
    "de_verben": {
        "branch": "de",
        "offset": 26,
        "title": "Verben",
        "icon": "minecraft:iron_pickaxe",
        "notable": ("Verb-Meister", "irons_spellbooks:mana_upgrade_orb"),
        "keystone": ("Unendlicher Fokus", "irons_spellbooks:diamond_spell_book"),
        "small_stats": [
            ("puffish_attributes:mining_speed", 0.04, "multiply_total"),
            ("irons_spellbooks:max_mana", 5, "addition"),
            ("irons_spellbooks:mana_regen", 0.01, "addition"),
        ],
        "notable_rewards": [
            ("puffish_attributes:mining_speed", 0.08, "multiply_total"),
            ("irons_spellbooks:max_mana", 15, "addition"),
            ("irons_spellbooks:mana_regen", 0.03, "addition"),
        ],
        "keystone_rewards": [
            ("irons_spellbooks:max_mana", 30, "addition"),
            ("puffish_attributes:mining_speed", 0.15, "multiply_total"),
            ("irons_spellbooks:cooldown_reduction", 0.05, "addition"),
        ],
    },
    # Combat
    "combat_blade": {
        "branch": "combat",
        "offset": -26,
        "title": "Blade",
        "icon": "minecraft:iron_sword",
        "notable": ("Sword Saint", "minecraft:diamond_sword"),
        "keystone": ("Unbroken Blades", "minecraft:netherite_sword"),
        "small_stats": [
            ("puffish_attributes:melee_damage", 0.04, "multiply_total"),
            ("generic.attack_speed", 0.02, "multiply_base"),
            ("generic.attack_damage", 0.5, "addition"),
        ],
        "notable_rewards": [
            ("puffish_attributes:melee_damage", 0.10, "multiply_total"),
            ("generic.attack_speed", 0.05, "multiply_base"),
            ("generic.attack_damage", 1, "addition"),
        ],
        "keystone_rewards": [
            ("puffish_attributes:melee_damage", 0.20, "multiply_total"),
            ("generic.max_health", 4, "addition"),
            ("generic.attack_speed", 0.08, "multiply_base"),
        ],
    },
    "combat_volley": {
        "branch": "combat",
        "offset": 0,
        "title": "Volley",
        "icon": "minecraft:bow",
        "notable": ("Deadeye", "minecraft:crossbow"),
        "keystone": ("Storm of Arrows", "minecraft:arrow"),
        "small_stats": [
            ("puffish_attributes:ranged_damage", 0.04, "multiply_total"),
            ("generic.movement_speed", 0.02, "multiply_base"),
            ("generic.luck", 1, "addition"),
        ],
        "notable_rewards": [
            ("puffish_attributes:ranged_damage", 0.10, "multiply_total"),
            ("generic.movement_speed", 0.04, "multiply_base"),
            ("generic.luck", 1, "addition"),
        ],
        "keystone_rewards": [
            ("puffish_attributes:ranged_damage", 0.20, "multiply_total"),
            ("puffish_attributes:sprinting_speed", 0.08, "multiply_total"),
            ("generic.luck", 2, "addition"),
        ],
    },
    "combat_bulwark": {
        "branch": "combat",
        "offset": 26,
        "title": "Bulwark",
        "icon": "minecraft:iron_chestplate",
        "notable": ("Iron Wall", "minecraft:shield"),
        "keystone": ("Unbreakable", "minecraft:netherite_chestplate"),
        "small_stats": [
            ("generic.armor", 1, "addition"),
            ("generic.armor_toughness", 1, "addition"),
            ("puffish_attributes:resistance", 0.03, "multiply_total"),
        ],
        "notable_rewards": [
            ("generic.armor", 3, "addition"),
            ("generic.armor_toughness", 2, "addition"),
            ("puffish_attributes:resistance", 0.06, "multiply_total"),
        ],
        "keystone_rewards": [
            ("generic.max_health", 4, "addition"),
            ("generic.armor", 4, "addition"),
            ("puffish_attributes:resistance", 0.10, "multiply_total"),
        ],
    },
    # Survival & utility
    "survival_vitality": {
        "branch": "survival",
        "offset": -26,
        "title": "Vitality",
        "icon": "minecraft:golden_apple",
        "notable": ("Second Wind", "minecraft:enchanted_golden_apple"),
        "keystone": ("Undying Will", "minecraft:totem_of_undying"),
        "small_stats": [
            ("generic.max_health", 1, "addition"),
            ("puffish_attributes:healing", 0.03, "multiply_total"),
            ("puffish_attributes:natural_regeneration", 0.05, "multiply_total"),
        ],
        "notable_rewards": [
            ("generic.max_health", 3, "addition"),
            ("puffish_attributes:healing", 0.08, "multiply_total"),
            ("puffish_attributes:natural_regeneration", 0.10, "multiply_total"),
        ],
        "keystone_rewards": [
            ("generic.max_health", 6, "addition"),
            ("puffish_attributes:healing", 0.12, "multiply_total"),
            ("puffish_attributes:natural_regeneration", 0.25, "multiply_total"),
        ],
    },
    "survival_agility": {
        "branch": "survival",
        "offset": 0,
        "title": "Agility",
        "icon": "minecraft:feather",
        "notable": ("Windstep", "minecraft:rabbit_foot"),
        "keystone": ("Worldwalker", "minecraft:elytra"),
        "small_stats": [
            ("generic.movement_speed", 0.02, "multiply_base"),
            ("puffish_attributes:sprinting_speed", 0.03, "multiply_total"),
            ("puffish_attributes:jump", 0.03, "multiply_total"),
        ],
        "notable_rewards": [
            ("generic.movement_speed", 0.05, "multiply_base"),
            ("puffish_attributes:sprinting_speed", 0.08, "multiply_total"),
            ("puffish_attributes:jump", 0.05, "multiply_total"),
        ],
        "keystone_rewards": [
            ("generic.movement_speed", 0.10, "multiply_base"),
            ("puffish_attributes:sprinting_speed", 0.15, "multiply_total"),
            ("generic.luck", 3, "addition"),
        ],
    },
    "survival_fortune": {
        "branch": "survival",
        "offset": 26,
        "title": "Fortune",
        "icon": "minecraft:emerald",
        "notable": ("Treasure Hunter", "minecraft:diamond"),
        "keystone": ("Fortuna's Favor", "minecraft:nether_star"),
        "small_stats": [
            ("generic.luck", 1, "addition"),
            ("puffish_attributes:mining_speed", 0.04, "multiply_total"),
            ("puffish_attributes:experience", 0.04, "multiply_total"),
        ],
        "notable_rewards": [
            ("generic.luck", 2, "addition"),
            ("puffish_attributes:mining_speed", 0.08, "multiply_total"),
            ("puffish_attributes:experience", 0.08, "multiply_total"),
        ],
        "keystone_rewards": [
            ("generic.luck", 4, "addition"),
            ("puffish_attributes:experience", 0.15, "multiply_total"),
            ("puffish_attributes:mining_speed", 0.10, "multiply_total"),
        ],
    },
    # Arcane core clusters
    "magic_mana": {
        "branch": "magic",
        "offset": -26,
        "title": "Mana",
        "icon": "irons_spellbooks:mana_upgrade_orb",
        "notable": ("Arcane Reservoir", "irons_spellbooks:diamond_spell_book"),
        "keystone": ("Infinite Wellspring", "irons_spellbooks:netherite_spell_book"),
        "small_stats": [
            ("irons_spellbooks:max_mana", 5, "addition"),
            ("irons_spellbooks:mana_regen", 0.01, "addition"),
            ("irons_spellbooks:spell_power", 0.01, "addition"),
        ],
        "notable_rewards": [
            ("irons_spellbooks:max_mana", 15, "addition"),
            ("irons_spellbooks:mana_regen", 0.04, "addition"),
            ("irons_spellbooks:spell_power", 0.03, "addition"),
        ],
        "keystone_rewards": [
            ("irons_spellbooks:max_mana", 30, "addition"),
            ("irons_spellbooks:mana_regen", 0.08, "addition"),
            ("irons_spellbooks:cooldown_reduction", 0.05, "addition"),
        ],
    },
    "magic_precision": {
        "branch": "magic",
        "offset": 0,
        "title": "Precision",
        "icon": "irons_spellbooks:cooldown_upgrade_orb",
        "notable": ("Arcane Flow", "irons_spellbooks:arcane_essence"),
        "keystone": ("Timeless Caster", "irons_spellbooks:legendary_ink"),
        "small_stats": [
            ("irons_spellbooks:cooldown_reduction", 0.01, "addition"),
            ("irons_spellbooks:cast_time_reduction", 0.02, "addition"),
            ("irons_spellbooks:spell_power", 0.01, "addition"),
        ],
        "notable_rewards": [
            ("irons_spellbooks:cooldown_reduction", 0.05, "addition"),
            ("irons_spellbooks:cast_time_reduction", 0.05, "addition"),
            ("irons_spellbooks:spell_power", 0.03, "addition"),
        ],
        "keystone_rewards": [
            ("irons_spellbooks:cooldown_reduction", 0.10, "addition"),
            ("irons_spellbooks:cast_time_reduction", 0.10, "addition"),
            ("irons_spellbooks:spell_power", 0.05, "addition"),
        ],
    },
    "magic_ward": {
        "branch": "magic",
        "offset": 26,
        "title": "Ward",
        "icon": "irons_spellbooks:protection_upgrade_orb",
        "notable": ("Arcane Bulwark", "irons_spellbooks:epic_ink"),
        "keystone": ("Unbending Ward", "irons_spellbooks:arcane_ingot"),
        "small_stats": [
            ("irons_spellbooks:spell_resist", 0.01, "addition"),
            ("irons_spellbooks:spell_power", 0.01, "addition"),
            ("generic.max_health", 1, "addition"),
        ],
        "notable_rewards": [
            ("irons_spellbooks:spell_resist", 0.05, "addition"),
            ("irons_spellbooks:spell_power", 0.05, "addition"),
            ("generic.max_health", 2, "addition"),
        ],
        "keystone_rewards": [
            ("irons_spellbooks:spell_resist", 0.10, "addition"),
            ("irons_spellbooks:spell_power", 0.08, "addition"),
            ("generic.armor", 4, "addition"),
        ],
    },
}

SCHOOLS = [
    ("fire", "Fire", "irons_spellbooks:fire_rune", "Pyromancer's Heart", "irons_spellbooks:fire_rune"),
    ("ice", "Ice", "irons_spellbooks:ice_rune", "Cryomancer's Heart", "irons_spellbooks:ice_rune"),
    ("lightning", "Lightning", "irons_spellbooks:lightning_rune", "Stormcaller's Heart", "irons_spellbooks:lightning_rune"),
    ("holy", "Holy", "irons_spellbooks:holy_rune", "Lightbringer's Heart", "irons_spellbooks:holy_rune"),
    ("nature", "Nature", "irons_spellbooks:nature_rune", "Grovekeeper's Heart", "irons_spellbooks:nature_rune"),
    ("blood", "Blood", "irons_spellbooks:blood_rune", "Sanguine Heart", "irons_spellbooks:blood_rune"),
    ("ender", "Ender", "irons_spellbooks:ender_rune", "Voidwalker's Heart", "irons_spellbooks:ender_rune"),
    ("evocation", "Evocation", "irons_spellbooks:evocation_rune", "Archsummoner's Heart", "irons_spellbooks:evocation_rune"),
    ("eldritch", "Eldritch", "irons_spellbooks:epic_ink", "Eldritch Ascendant", "irons_spellbooks:arcane_rune"),
]

BRANCHES = {
    "en": {
        "angle": 225,
        "title": "English — IELTS Guild",
        "icon": "minecraft:writable_book",
        "gateway_title": "Wordbound Initiate",
        "gateway_stats": [
            ("puffish_attributes:experience", 0.03, "multiply_total"),
            ("irons_spellbooks:max_mana", 5, "addition"),
        ],
    },
    "de": {
        "angle": 315,
        "title": "Deutsch — Lernpfad",
        "icon": "minecraft:book",
        "gateway_title": "Sprachschüler",
        "gateway_stats": [
            ("generic.max_health", 2, "addition"),
            ("puffish_attributes:healing", 0.03, "multiply_total"),
        ],
    },
    "combat": {
        "angle": 170,
        "title": "Combat — Steel & Shot",
        "icon": "minecraft:iron_sword",
        "gateway_title": "Battle Adept",
        "gateway_stats": [
            ("puffish_attributes:melee_damage", 0.03, "multiply_total"),
            ("generic.armor", 1, "addition"),
        ],
    },
    "survival": {
        "angle": 80,
        "title": "Survival — Body & Fortune",
        "icon": "minecraft:golden_apple",
        "gateway_title": "Pathfinder",
        "gateway_stats": [
            ("generic.max_health", 2, "addition"),
            ("generic.movement_speed", 0.02, "multiply_base"),
        ],
    },
    "magic": {
        "angle": 0,
        "title": "Iron's Magic — Arcane Codex",
        "icon": "irons_spellbooks:netherite_spell_book",
        "gateway_title": "Arcane Initiate",
        "gateway_stats": [
            ("irons_spellbooks:spell_power", 0.03, "addition"),
            ("irons_spellbooks:max_mana", 5, "addition"),
        ],
    },
}

SPELL_CAST_EXPERIENCE = {
    "experience_per_level": {
        "type": "values",
        "data": {
            "values": [
                250, 250, 250, 250, 250, 250, 250, 250,
                300, 335, 370, 405, 440, 475, 510, 545,
                580, 615, 650, 685, 720, 755, 790, 825,
                860, 895, 930, 965, 1000, 1035, 1070, 1105,
                1140, 1175, 1210, 1245, 1280, 1315, 1350, 1385,
                1420, 1455, 1490, 1525, 1560, 1595, 1630, 1665,
                1700, 1720,
            ]
        },
    },
    "sources": [
        {
            "type": "pufferfish_unofficial_additions:spell_casting",
            "data": {
                "variables": {
                    "level": {"operations": [{"type": "level"}]},
                    "is_common": {
                        "operations": [
                            {"type": "rarity_name"},
                            {"type": "puffish_skills:test", "data": {"value": "COMMON"}},
                            {"type": "switch", "data": {"true": 1, "false": 0}},
                        ]
                    },
                    "is_uncommon": {
                        "operations": [
                            {"type": "rarity_name"},
                            {"type": "puffish_skills:test", "data": {"value": "UNCOMMON"}},
                            {"type": "switch", "data": {"true": 3, "false": 0}},
                        ]
                    },
                    "is_rare": {
                        "operations": [
                            {"type": "rarity_name"},
                            {"type": "puffish_skills:test", "data": {"value": "RARE"}},
                            {"type": "switch", "data": {"true": 5, "false": 0}},
                        ]
                    },
                    "is_epic": {
                        "operations": [
                            {"type": "rarity_name"},
                            {"type": "puffish_skills:test", "data": {"value": "EPIC"}},
                            {"type": "switch", "data": {"true": 7, "false": 0}},
                        ]
                    },
                    "is_legendary": {
                        "operations": [
                            {"type": "rarity_name"},
                            {"type": "puffish_skills:test", "data": {"value": "LEGENDARY"}},
                            {"type": "switch", "data": {"true": 10, "false": 0}},
                        ]
                    },
                    "is_eldritch": {
                        "operations": [
                            {"type": "school"},
                            {"type": "puffish_skills:test", "data": {"school": "irons_spellbooks:eldritch"}},
                            {"type": "switch", "data": {"true": 1.5, "false": 1}},
                        ]
                    },
                    "mana_cost": {"operations": [{"type": "mana_cost"}]},
                    "mana_cost_per_second": {"operations": [{"type": "mana_cost_per_second"}]},
                    "expected_ticks": {"operations": [{"type": "expected_ticks"}]},
                    "is_continuous": {
                        "operations": [
                            {"type": "spell"},
                            {"type": "cast_type"},
                            {"type": "puffish_skills:test", "data": {"value": "CONTINUOUS"}},
                            {"type": "switch", "data": {"true": 1, "false": 0}},
                        ]
                    },
                },
                "experience": [
                    {
                        "condition": "is_continuous",
                        "expression": "max((((is_common + is_uncommon + is_rare + is_epic + is_legendary) + level + (mana_cost_per_second / 10)) / 6) * is_eldritch, 1)",
                    },
                    {
                        "condition": "!is_continuous",
                        "expression": "((is_common + is_uncommon + is_rare + is_epic + is_legendary) + level + (mana_cost / 10)) * is_eldritch",
                    },
                ],
            },
        }
    ],
}


def add_cluster(
    tree: TreeBuilder,
    cluster_id: str,
    spec: dict,
    branch_origin: tuple[int, int],
    branch_angle: float,
    spine_id: str,
    entry_radius: float = 380,
) -> tuple[int, int]:
    offset = spec.get("offset", 0)
    angle = branch_angle + offset
    cx, cy = polar(angle, entry_radius)
    center = (branch_origin[0] + cx, branch_origin[1] + cy)
    ring_radius = 72
    ring_ids: list[str] = []
    for i in range(6):
        node_id = f"{cluster_id}_r{i+1}"
        ring_angle = angle + 180 + i * 60
        add_polar_node(
            tree,
            node_id,
            "",
            center,
            ring_angle,
            ring_radius,
        )
        ring_ids.append(node_id)

    # definitions for ring nodes
    for i, node_id in enumerate(ring_ids):
        stat = spec["small_stats"][i % len(spec["small_stats"])]
        rewards = stat_pool([stat])
        tree.add_definition(
            f"{node_id}_def",
            f"{spec['title']} {i + 1}",
            combined_description(rewards),
            1,
            rewards,
            spec["icon"],
        )
        tree.skills[node_id]["definition"] = f"{node_id}_def"
    # ring cycle
    for i in range(6):
        tree.connect(ring_ids[i], ring_ids[(i + 1) % 6])
    # entry is the ring node closest to the spine/hub (angle + 180)
    entry_index = 0
    tree.connect(spine_id, ring_ids[entry_index])

    notable_title, notable_icon = spec["notable"]
    notable_rewards = stat_pool(spec["notable_rewards"])
    notable_def = tree.add_definition(
        f"{cluster_id}_notable_def",
        notable_title,
        combined_description(notable_rewards),
        3,
        notable_rewards,
        notable_icon,
        frame="goal",
    )
    notable_id = f"{cluster_id}_notable"
    tree.add_node(notable_id, notable_def, center[0], center[1])
    for i in (0, 2, 4):
        tree.connect(notable_id, ring_ids[i])

    keystone_title, keystone_icon = spec["keystone"]
    keystone_rewards = stat_pool(spec["keystone_rewards"])
    keystone_def = tree.add_definition(
        f"{cluster_id}_keystone_def",
        keystone_title,
        combined_description(keystone_rewards),
        6,
        keystone_rewards,
        keystone_icon,
        frame="challenge",
    )
    keystone_id = f"{cluster_id}_keystone"
    kx, ky = polar(angle, entry_radius + 170)
    tree.add_node(keystone_id, keystone_def, branch_origin[0] + kx, branch_origin[1] + ky)
    tree.connect(notable_id, keystone_id)
    return center


def add_school_cluster(
    tree: TreeBuilder,
    index: int,
    school: tuple[str, str, str, str, str],
    origin: tuple[int, int],
    spine_id: str,
) -> None:
    key, label, icon, notable_title, notable_icon = school
    cluster_id = f"magic_{key}"
    # Spread nine school wheels on a wide fan on the right side of the tree.
    angle = -56 + index * 14
    cx, cy = polar(angle, 760)
    center = (origin[0] + cx, origin[1] + cy)
    ring_radius = 64
    power_attr = f"irons_spellbooks:{key}_spell_power"
    resist_attr = f"irons_spellbooks:{key}_magic_resist"
    ring_stats = [
        (power_attr, 0.01, "addition"),
        (resist_attr, 0.02, "addition"),
        (power_attr, 0.02, "addition"),
        (resist_attr, 0.03, "addition"),
        (power_attr, 0.01, "addition"),
        (resist_attr, 0.02, "addition"),
    ]
    ring_ids = []
    for i in range(6):
        node_id = f"{cluster_id}_r{i+1}"
        ring_angle = angle + 180 + i * 60
        add_polar_node(tree, node_id, "", center, ring_angle, ring_radius)
        ring_ids.append(node_id)
        rewards = stat_pool([ring_stats[i]])
        tree.add_definition(
            f"{node_id}_def",
            f"{label} {i + 1}",
            combined_description(rewards),
            1,
            rewards,
            icon,
        )
        tree.skills[node_id]["definition"] = f"{node_id}_def"
    for i in range(6):
        tree.connect(ring_ids[i], ring_ids[(i + 1) % 6])
    tree.connect(spine_id, ring_ids[0])

    notable_rewards = stat_pool(
        [
            (power_attr, 0.05, "addition"),
            (resist_attr, 0.05, "addition"),
        ]
    )
    notable_def = tree.add_definition(
        f"{cluster_id}_notable_def",
        notable_title,
        combined_description(notable_rewards),
        3,
        notable_rewards,
        notable_icon,
        frame="goal",
    )
    notable_id = f"{cluster_id}_notable"
    tree.add_node(notable_id, notable_def, center[0], center[1])
    for i in (0, 2, 4):
        tree.connect(notable_id, ring_ids[i])

    keystone_rewards = stat_pool(
        [
            (power_attr, 0.08, "addition"),
            (resist_attr, 0.08, "addition"),
        ]
    )
    keystone_def = tree.add_definition(
        f"{cluster_id}_keystone_def",
        f"{label} Ascendant",
        combined_description(keystone_rewards),
        6,
        keystone_rewards,
        "irons_spellbooks:arcane_rune",
        frame="challenge",
    )
    keystone_id = f"{cluster_id}_keystone"
    kx, ky = polar(angle, 760 + 150)
    tree.add_node(keystone_id, keystone_def, origin[0] + kx, origin[1] + ky)
    tree.connect(notable_id, keystone_id)


def build() -> TreeBuilder:
    tree = TreeBuilder()
    hub_rewards = stat_pool(
        [
            ("generic.max_health", 2, "addition"),
            ("irons_spellbooks:max_mana", 5, "addition"),
            ("irons_spellbooks:spell_power", 0.03, "addition"),
        ]
    )
    hub_def = tree.add_definition(
        "hub_def",
        "FreestyleRPG — Path of Word & Magic",
        "Root of the unified Path. "
            + combined_description(hub_rewards)
            + ". Unlock branches with learning points and Iron's spell casting XP.",
        1,
        hub_rewards,
        "irons_spellbooks:netherite_spell_book",
        frame="challenge",
    )
    tree.add_node("hub", hub_def, 0, 0, root=True)

    for branch_id, branch in BRANCHES.items():
        angle = branch["angle"]
        gateway_def = tree.add_definition(
            f"{branch_id}_gateway_def",
            branch["gateway_title"],
            combined_description(stat_pool(branch["gateway_stats"])),
            1,
            stat_pool(branch["gateway_stats"]),
            branch["icon"],
        )
        gateway_id = f"{branch_id}_gateway"
        gx, gy = polar(angle, 170)
        tree.add_node(gateway_id, gateway_def, gx, gy)
        tree.connect("hub", gateway_id)

        spine_def = tree.add_definition(
            f"{branch_id}_spine_def",
            f"{branch['title']} — Core",
            combined_description(
                stat_pool(
                    [
                        (
                            "irons_spellbooks:spell_power",
                            0.02,
                            "addition",
                        ),
                        (
                            "generic.max_health",
                            1,
                            "addition",
                        ),
                    ]
                )
            ),
            1,
            stat_pool(
                [
                    ("irons_spellbooks:spell_power", 0.02, "addition"),
                    ("generic.max_health", 1, "addition"),
                ]
            ),
            branch["icon"],
        )
        spine_id = f"{branch_id}_spine"
        sx, sy = polar(angle, 285)
        tree.add_node(spine_id, spine_def, sx, sy)
        tree.connect(gateway_id, spine_id)

        clusters = [
            cid for cid, spec in CLUSTER_SPECS.items() if spec["branch"] == branch_id
        ]
        for cid in clusters:
            add_cluster(tree, cid, CLUSTER_SPECS[cid], (0, 0), angle, spine_id, entry_radius=390)

        if branch_id == "magic":
            for idx, school in enumerate(SCHOOLS):
                add_school_cluster(tree, idx, school, (0, 0), spine_id)

    return tree


def main() -> None:
    tree = build()
    OUT.mkdir(parents=True, exist_ok=True)
    category = {
        "unlocked_by_default": True,
        "title": "FreestyleRPG — Path of Word & Magic",
        "description": "One unified passive tree: English/Deutsch learning, RPG combat and survival, and Iron's Spells magic.",
        "extra_description": (
            "Earn points from mastery, theories, exams, daily goals and Iron's spell casting. "
            "Spend them on PoE-style wheels: Speech/Writing/Reading, Artikel/Fälle/Verben, "
            "Mana/Precision/Ward, nine spell schools, combat, survival and fortune."
        ),
        "icon": {"type": "item", "data": {"item": "irons_spellbooks:netherrite_spell_book"}},
        "background": "textures/gui/advancements/backgrounds/adventure.png",
        "starting_points": 1,
    }
    # Fix icon id defensively (the actual Iron's item is netherite_spell_book).
    category["icon"]["data"]["item"] = "irons_spellbooks:netherite_spell_book"
    (OUT / "category.json").write_text(
        json.dumps(category, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    (OUT / "definitions.json").write_text(
        json.dumps(tree.definitions, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    (OUT / "skills.json").write_text(
        json.dumps(tree.skills, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    (OUT / "connections.json").write_text(
        json.dumps({"normal": {"bidirectional": tree.edge_list()}}, ensure_ascii=False, indent=2)
        + "\n",
        encoding="utf-8",
    )
    (OUT / "experience.json").write_text(
        json.dumps(SPELL_CAST_EXPERIENCE, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    total_cost = sum(d["cost"] for d in tree.definitions.values())
    print(
        f"Wrote {OUT}: {len(tree.skills)} nodes, {len(tree.definitions)} definitions, "
        f"{len(tree.edges)} edges, {total_cost} total cost"
    )


if __name__ == "__main__":
    main()
