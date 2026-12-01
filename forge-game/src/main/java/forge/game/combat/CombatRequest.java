package forge.game.combat;

/** Borrowed native request identity; consumers must match instances, not structural equality. */
public sealed interface CombatRequest permits CombatDeclarationRequest, CombatOrderingRequest, CombatDamageRequest { }
