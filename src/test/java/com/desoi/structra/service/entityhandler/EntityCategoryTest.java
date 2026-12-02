package com.desoi.structra.service.entityhandler;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EntityCategoryTest {

    @ParameterizedTest
    @ValueSource(strings = {"PLAYER", "ITEM", "DROPPED_ITEM", "EXPERIENCE_ORB"})
    void ignoredTypes(String type) {
        assertEquals(EntityCategory.IGNORED, EntityCategory.of(type));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ARMOR_STAND", "ITEM_FRAME", "GLOW_ITEM_FRAME", "PAINTING",
            "BLOCK_DISPLAY", "ITEM_DISPLAY", "TEXT_DISPLAY", "INTERACTION",
            "LEASH_KNOT", "LEASH_HITCH", "END_CRYSTAL", "ENDER_CRYSTAL"
    })
    void decorativeTypes(String type) {
        assertEquals(EntityCategory.DECORATIVE, EntityCategory.of(type));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "MINECART", "MINECART_CHEST", "MINECART_FURNACE", "MINECART_TNT",
            "MINECART_HOPPER", "MINECART_MOB_SPAWNER", "MINECART_COMMAND"
    })
    void minecartsBefore1205AreDecorative(String type) {
        assertEquals(EntityCategory.DECORATIVE, EntityCategory.of(type));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "CHEST_MINECART", "FURNACE_MINECART", "TNT_MINECART",
            "HOPPER_MINECART", "SPAWNER_MINECART", "COMMAND_BLOCK_MINECART"
    })
    void minecartsSince1205AreDecorative(String type) {
        assertEquals(EntityCategory.DECORATIVE, EntityCategory.of(type));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "BOAT", "CHEST_BOAT", "OAK_BOAT", "OAK_CHEST_BOAT",
            "PALE_OAK_CHEST_BOAT", "BAMBOO_RAFT", "BAMBOO_CHEST_RAFT"
    })
    void boatsAndRaftsAreDecorative(String type) {
        assertEquals(EntityCategory.DECORATIVE, EntityCategory.of(type));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ZOMBIE", "VILLAGER", "COW", "ITEM_DISPLAY_UNKNOWN", "ARROW"})
    void otherTypes(String type) {
        assertEquals(EntityCategory.OTHER, EntityCategory.of(type));
    }

    @ParameterizedTest
    @ValueSource(strings = {"armor_stand", "Oak_Boat", "player"})
    void typeNamesAreCaseInsensitive(String type) {
        assertEquals(EntityCategory.of(type.toUpperCase(java.util.Locale.ROOT)), EntityCategory.of(type));
    }
}
