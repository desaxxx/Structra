package com.desoi.structra.service.entityhandler;

import org.bukkit.entity.EntityType;

import java.util.Locale;
import java.util.Set;

public enum EntityCategory {
    DECORATIVE,
    IGNORED,
    OTHER;

    private static final Set<String> DECORATIVE_ENTITY_TYPES = Set.of(
            "ARMOR_STAND",
            "ITEM_FRAME",
            "GLOW_ITEM_FRAME",
            "PAINTING",
            "BLOCK_DISPLAY",
            "ITEM_DISPLAY",
            "TEXT_DISPLAY",
            "LEASH_KNOT", "LEASH_HITCH",
            "INTERACTION",
            "END_CRYSTAL", "ENDER_CRYSTAL"
    );

    private static final Set<String> IGNORED_ENTITY_TYPES = Set.of(
            "PLAYER",
            "ITEM", "DROPPED_ITEM",
            "EXPERIENCE_ORB"
    );

    public static EntityCategory of(String typeName) {
        String typeNameUpperCase = typeName.toUpperCase(Locale.ROOT);
        if (IGNORED_ENTITY_TYPES.contains(typeNameUpperCase)) {
            return IGNORED;
        }
        return DECORATIVE_ENTITY_TYPES.contains(typeNameUpperCase) || typeNameUpperCase.endsWith("BOAT") || typeNameUpperCase.endsWith("RAFT") || typeNameUpperCase.contains("MINECART")
                ? DECORATIVE
                : OTHER;
    }
}
