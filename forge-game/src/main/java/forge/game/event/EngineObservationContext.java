package forge.game.event;

/**
 * Borrowed, synchronous engine metadata for an observational adapter.
 * This is not an Event: it must not be retained, posted to EventBus or used as a rules command.
 * Family adapters recognize only their own supported context types.
 */
public interface EngineObservationContext { }
