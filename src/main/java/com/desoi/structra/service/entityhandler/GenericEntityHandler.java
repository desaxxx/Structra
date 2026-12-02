package com.desoi.structra.service.entityhandler;

import com.desoi.structra.util.Wrapper;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.NumericNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.util.TriState;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pose;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public abstract class GenericEntityHandler<E extends Entity> implements IEntityHandler<E> {

    private static final boolean HAS_INVULNERABLE_TIME = hasMethod(Entity.class, "getInvulnerableTime"); // 26.3.build.249~
    private static final boolean HAS_PERSISTENCE_REQUIRED = hasMethod(Mob.class, "isPersistenceRequired"); // 26.3.build.256~

    private static boolean hasMethod(Class<?> type, String name) {
        try {
            type.getMethod(name);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    @Override
    public void save(@NotNull E entity, @NotNull ObjectNode node) {
        int minecraft = Wrapper.getInstance().getVersion();

        String customName = entity.getCustomName();
        if (customName != null) node.put("CustomName", customName);

        node.put("CustomNameVisible", entity.isCustomNameVisible());
        node.put("Glowing", entity.isGlowing());
        node.put("Gravity", entity.hasGravity());
        node.put("Invulnerable", entity.isInvulnerable());
        node.put("Persistent", entity.isPersistent());
        node.put("Silent", entity.isSilent());

        if (minecraft >= 11904) {
            node.put("VisibleByDefault", entity.isVisibleByDefault());
        }
        if (minecraft >= 12001) {
            // entity pose does not have a setter on 1.20
            node.put("Pose", entity.getPose().name());
        }
        if(minecraft >= 12004) {
            node.put("NoPhysics", entity.hasNoPhysics());
            node.put("Invisible", entity.isInvisible());
        }
        if (minecraft >= 12105) {
            node.put("VisualFire", entity.getVisualFire().name());
        } else {
            node.put("VisualFire", entity.isVisualFire());
        }
        if (HAS_INVULNERABLE_TIME) {
            node.put("InvulnerableTime", entity.getInvulnerableTime());
        }

        if (entity instanceof LivingEntity living) {
            node.put("AI", living.hasAI());
            node.put("CanPickupItems", living.getCanPickupItems());
            node.put("Collidable", living.isCollidable());
            node.put("Gliding", living.isGliding());
            node.put("MaximumAir", living.getMaximumAir());
            if (living instanceof Mob mob && HAS_PERSISTENCE_REQUIRED) {
                node.put("PersistenceRequired", mob.isPersistenceRequired());
            } else {
                node.put("RemoveWhenFarAway", living.getRemoveWhenFarAway());
            }
            if (minecraft >= 12111) {
                if (living.getWaypointColor() != null) {
                    node.put("WaypointColor", living.getWaypointColor().asARGB());
                }
                node.put("WaypointStyle", living.getWaypointStyle().asString());
            }
        }
    }

    protected abstract @Nullable Entity spawnAndLoad0(Location location, ObjectNode node);

    @Override
    public @Nullable Entity spawnAndLoad(Location location, ObjectNode node) {
        Entity entity = spawnAndLoad0(location, node);
        if (entity == null) return null;
        int minecraft = Wrapper.getInstance().getVersion();

        if (node.get("CustomName") instanceof TextNode customNameNode) {
            entity.setCustomName(customNameNode.asText());
        }

        if (node.get("CustomNameVisible") instanceof BooleanNode customNameVisibleNode) {
            entity.setCustomNameVisible(customNameVisibleNode.asBoolean());
        }
        if (node.get("Glowing") instanceof BooleanNode glowingNode) {
            entity.setGlowing(glowingNode.asBoolean());
        }
        if (node.get("Gravity") instanceof BooleanNode gravityNode) {
            entity.setGravity(gravityNode.asBoolean());
        }
        if (node.get("Invulnerable") instanceof BooleanNode invulnerableNode) {
            entity.setInvulnerable(invulnerableNode.asBoolean());
        }
        if (node.get("Persistent") instanceof BooleanNode persistentNode) {
            entity.setPersistent(persistentNode.asBoolean());
        }
        if (node.get("Silent") instanceof BooleanNode silentNode) {
            entity.setSilent(silentNode.asBoolean());
        }

        if (minecraft >= 11904 && node.get("VisibleByDefault") instanceof BooleanNode visibleByDefaultNode) {
            entity.setVisibleByDefault(visibleByDefaultNode.asBoolean());
        }
        if (minecraft >= 12001 && node.get("Pose") instanceof TextNode poseNode) {
            // entity pose does not have a setter on 1.20
            try {
                entity.setPose(Pose.valueOf(poseNode.asText().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {}
        }
        if (minecraft >= 12004) {
            if (node.get("NoPhysics") instanceof BooleanNode noPhysicsNode) {
                entity.setNoPhysics(noPhysicsNode.asBoolean());
            }
            if (node.get("Invisible") instanceof BooleanNode invisibleNode) {
                entity.setInvisible(invisibleNode.asBoolean());
            }
        }
        if (minecraft >= 12105 && node.get("VisualFire") instanceof TextNode visualFireNode) {
            try {
                entity.setVisualFire(TriState.valueOf(visualFireNode.asText()));
            } catch (IllegalArgumentException ignored) {}
        } else if (node.get("VisualFire") instanceof BooleanNode visualFireNode) {
            entity.setVisualFire(visualFireNode.asBoolean());
        }
        if (HAS_INVULNERABLE_TIME && node.get("InvulnerableTime") instanceof NumericNode invulnerableTimeNode) {
            entity.setInvulnerableTime(invulnerableTimeNode.asInt());
        }

        if (entity instanceof LivingEntity living) {
            if (node.get("AI") instanceof BooleanNode aiNode) {
                living.setAI(aiNode.asBoolean());
            }
            if (node.get("CanPickupItems") instanceof BooleanNode canPickupItemsNode) {
                living.setCanPickupItems(canPickupItemsNode.asBoolean());
            }
            if (node.get("Collidable") instanceof BooleanNode collidableNode) {
                living.setCollidable(collidableNode.asBoolean());
            }
            if (node.get("Gliding") instanceof BooleanNode glidingNode) {
                living.setGliding(glidingNode.asBoolean());
            }
            if (node.get("MaximumAir") instanceof NumericNode maximumAirNode) {
                living.setMaximumAir(maximumAirNode.asInt());
            }
            if (living instanceof Mob mob && HAS_PERSISTENCE_REQUIRED) {
                if (node.get("PersistenceRequired") instanceof BooleanNode persistenceRequiredNode) {
                    mob.setPersistenceRequired(persistenceRequiredNode.asBoolean());
                }
            } else {
                if (node.get("RemoveWhenFarAway") instanceof BooleanNode removeWhenFarAwayNode) {
                    living.setRemoveWhenFarAway(removeWhenFarAwayNode.asBoolean());
                }
            }
            if (minecraft >= 12111) {
                if (node.get("WaypointColor") instanceof NumericNode waypointColorNode) {
                    living.setWaypointColor(Color.fromARGB(waypointColorNode.asInt()));
                }
                if (node.get("WaypointStyle") instanceof TextNode waypointStyleNode) {
                    try {
                        living.setWaypointStyle(Key.key(waypointStyleNode.asText()));
                    } catch (InvalidKeyException ignored) {}
                }
            }
        }

        return entity;
    }
}
