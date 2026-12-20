package forge.game.player;

/**
 * Synchronous, observation-only handle owned by one effect iteration.
 * The effect retains all decisions and application. Implementations must
 * detach evidence immediately and contain diagnostic failures.
 */
public interface ResolutionChoice<T> {
    void confirmed(boolean answer, T eligible);
    void proposed(T selection);
    void submitted(T batch);
    void returned(T result);
    void finish(boolean completed);
}
