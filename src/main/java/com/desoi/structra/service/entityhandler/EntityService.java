package com.desoi.structra.service.entityhandler;

import com.desoi.structra.service.entity.ArmorStandHandler;
import com.desoi.structra.service.entity.BlockDisplayHandler;
import com.desoi.structra.service.entity.ItemFrameHandler;
import com.desoi.structra.service.entity.PaintingHandler;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public class EntityService {

    private static final Map<EntityType, IEntityHandler<?>> handlers = new HashMap<>();
    private static final Map<EntityType, IEntityHandler<?>> genericHandlers = new HashMap<>();

    static {
        handlers.put(EntityType.ARMOR_STAND, new ArmorStandHandler());
        tryPutting("BLOCK_DISPLAY", new BlockDisplayHandler());
        handlers.put(EntityType.ITEM_FRAME, new ItemFrameHandler(EntityType.ITEM_FRAME));
        handlers.put(EntityType.GLOW_ITEM_FRAME, new ItemFrameHandler(EntityType.GLOW_ITEM_FRAME));
        handlers.put(EntityType.PAINTING, new PaintingHandler());
    }

    private static void tryPutting(@NotNull String entityType, @NotNull IEntityHandler<?> handler) {
        try {
            EntityType enumValue = Enum.valueOf(EntityType.class, entityType);
            handlers.put(enumValue, handler);
        } catch (IllegalArgumentException ignored) {}
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public static <E extends Entity> IEntityHandler<E> getHandler(EntityType type) {
        IEntityHandler<?> handler = handlers.get(type);
        if (handler == null) {
            if (!type.isSpawnable() || EntityCategory.of(type.name()) == EntityCategory.IGNORED) return null;
            handler = genericHandlers.computeIfAbsent(type, t -> new SimpleEntityHandler(t));
        }
        return (IEntityHandler<E>) handler;
    }

    @SuppressWarnings("unchecked")
    public static @Nullable <E extends Entity> IEntityHandler<E> getHandler(String type) {
        try {
            return getHandler(EntityType.valueOf(type));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
