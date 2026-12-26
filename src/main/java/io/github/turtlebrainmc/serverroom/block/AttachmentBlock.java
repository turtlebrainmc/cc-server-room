package io.github.turtlebrainmc.serverroom.block;

/** A network block that uses up a port on the closest switch or router. */
public interface AttachmentBlock extends NetworkBlock {
    /** Whether it only works on a port of a PoE switch. */
    default boolean needsPoe() {
        return false;
    }
}
