package forge.ai;

/** Only detached, fixed scalar implementations may receive native check facts. */
sealed interface AiPriorityCheckState permits AiPriorityCandidates.Checks, AiPriorityWorkers.Assessment {
    void canPlay(AiPriorityCandidates.Check value);
    void canTarget(AiPriorityCandidates.Check value);
    void canPay(AiPriorityCandidates.Check value);
}
