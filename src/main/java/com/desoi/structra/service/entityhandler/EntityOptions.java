package com.desoi.structra.service.entityhandler;

import com.desoi.structra.command.CommandArgs;

public record EntityOptions(boolean decorations, boolean others) {

    public static final EntityOptions ALL = new EntityOptions(true, true);
    public static final EntityOptions NONE = new EntityOptions(false, false);

    public static EntityOptions from(CommandArgs args) {
        return new EntityOptions(!args.has("--skipDecorations"), !args.has("--skipEntities"));
    }

    public boolean allows(EntityCategory category) {
        return switch (category) {
            case DECORATIVE -> decorations;
            case OTHER -> others;
            case IGNORED -> false;
        };
    }
}
