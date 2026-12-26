package io.github.turtlebrainmc.serverroom.block;

/** A network block that uses up a port on the closest switch or router. */
public interface AttachmentBlock extends NetworkBlock {
    /** Whether it would rather have a port on a PoE switch, wherever that is, than the closest port. */
    default boolean prefersPoe() {
        return false;
    }
}
