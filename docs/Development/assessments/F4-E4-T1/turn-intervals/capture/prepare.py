"""Generate three instrumented classes and optionally the disposable V11 child."""
from pathlib import Path
import sys

if len(sys.argv) < 2 or sys.argv[2:] not in ([], ["--child"]):
    raise SystemExit("usage: prepare.py DEST [--child]")

dest = Path(sys.argv[1])
dest.mkdir()
capture = "forge.view.TurnCapture"


def edit(module, name, changes):
    path = Path(module, "src/main/java/forge", name + ".java")
    text = path.read_text()
    for anchor, replacement in changes:
        if text.count(anchor) != 1:
            raise ValueError(f"Review {path}: {anchor}")
        text = text.replace(anchor, replacement)
    (dest / path.name).write_text(text)


def bracket(action, expression, result="", seat="null", indent=16):
    """Keep the invocation in its original method, including thrown exceptions."""
    assignment = result + " = " if result else ""
    body = f'''{capture}.enter(game, "{action}", {seat});
boolean {action}Returned = false;
try {{
    {assignment}{expression};
    {action}Returned = true;
}} finally {{
    {capture}.leave(game, "{action}", {action}Returned);
}}'''
    return body.replace("\n", "\n" + " " * indent)


choose = "pPlayerPriority.getController().chooseSpellAbilityToPlayWithContext(request)"
play = "pPlayerPriority.getController().playChosenSpellAbility(sa)"
resolve = "game.getStack().resolveStack()"
edit("forge-game", "game/phase/PhaseHandler", [
    ("if (checkStateBasedEffects()) {\n                    // state-based effects",
     "boolean stopForState;\n                " + bracket("state", "checkStateBasedEffects()", "stopForState")
     + "\n                if (stopForState) {\n                    // state-based effects"),
    (f"chosenSa = {choose};", bracket("priority", choose, "chosenSa", "pPlayerPriority")),
    (f"if ({play}) {{", "boolean played;\n                    "
     + bracket("play", play, "played", "pPlayerPriority", 20) + "\n                    if (played) {"),
    (f"{resolve};", bracket("stack", resolve)),
    *[(f"                    declare{kind}TurnBasedAction();",
       "                    " + bracket(action, f"declare{kind}TurnBasedAction()", indent=20))
      for kind, action in (("Attackers", "attack"), ("Blockers", "block"))],
])

edit("forge-ai", "ai/AiController", [
    ("Card land = chooseBestLandToPlay(landsWannaPlay);", "Card land;\n                "
     + bracket("land", "chooseBestLandToPlay(landsWannaPlay)", "land", "player")),
    ("LandPlanner.choose(player, landList, this::landEntersTapped)",
     f"LandPlanner.choose(player, landList, c -> {capture}.question(game, true, landEntersTapped(c)))"),
    ("if (landEntersTapped(land)) {", f"if ({capture}.question(game, false, landEntersTapped(land))) {{"),
])

edit("forge-gui-desktop", "view/CommanderBenchmarkProgress", [
    ("startNanos = now;", "startNanos = now;\n        TurnCapture.start(this, now);"),
    ('snapshot(now - startNanos, "TURN_BEGAN",',
     'TurnCapture.turn(this, turn.turnNumber(), now - startNanos);\n            snapshot(now - startNanos, "TURN_BEGAN",'),
    ('snapshot(matchNanos, "MATCH_END",', 'TurnCapture.finish(this, matchNanos);\n            snapshot(matchNanos, "MATCH_END",'),
])

if sys.argv[2:] == ["--child"]:
    edit("forge-gui-desktop", "view/CommanderBenchmarkChild", [
        ("var subscription = game.observeEventEmission",
         "var capture = inspect ? null : TurnCapture.operations(game, progress, playerSeats);\n"
         "             var subscription = game.observeEventEmission"),
        ("progress.finish(matchNanos);",
         """progress.finish(matchNanos);
            try {
                capture.writeBound(output);
            } catch (IOException | RuntimeException failure) {
                System.err.println("Discarding turn capture: " + failure);
            }"""),
    ])
