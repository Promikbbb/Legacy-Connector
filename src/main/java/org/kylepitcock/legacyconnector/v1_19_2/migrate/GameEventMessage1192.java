package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.phys.Vec3;

/**
 * 1.19.2's {@code GameEvent.Message} (gone since 1.19.4, whose listeners take the event, its context and its position as parameters): a 1.19.2 listener's
 * {@code handleGameEvent(ServerLevel, Message)} is answered by a bridge from 1.21.1's {@code handleGameEvent(level, event, context, position)}, which
 * builds the message the way 1.19.2's dispatcher did (the listener as recipient, its source position as the recipient position).
 */
public record GameEventMessage1192(GameEvent gameEvent, Vec3 source, GameEvent.Context context, GameEventListener recipient, Vec3 recipientPos)
        implements Comparable<GameEventMessage1192> {

    /** The bridge's argument: {@code listener} is the bridge receiver. */
    public static GameEventMessage1192 of(Object listener, ServerLevel level, Holder<GameEvent> event, GameEvent.Context context, Vec3 source) {
        GameEventListener recipient = listener instanceof GameEventListener l ? l : null;
        Vec3 at = recipient == null ? source : recipient.getListenerSource().getPosition(level).orElse(source);
        return new GameEventMessage1192(event.value(), source, context, recipient, at);
    }

    /** 1.19.2: messages were delivered nearest first. */
    @Override
    public int compareTo(GameEventMessage1192 other) {
        return Double.compare(recipientPos.distanceToSqr(source), other.recipientPos.distanceToSqr(other.source));
    }
}
