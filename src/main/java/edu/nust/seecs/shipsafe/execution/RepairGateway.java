package edu.nust.seecs.shipsafe.execution;

import java.util.Map;

/**
 * Gateway for opening a reviewed repair pull request on a dedicated branch.
 * Implementations must never push directly to a deployment branch or auto-merge PRs.
 */
public interface RepairGateway {

    /**
     * Commits {@code updatedFiles} to {@code repairBranch} and opens a pull request
     * targeting {@code baseBranch} for human review.
     *
     * @param repository target repository in {@code owner/name} form
     * @param baseBranch protected base branch (e.g., {@code main})
     * @param repairBranch dedicated repair branch name
     * @param title pull request title
     * @param body pull request description with evidence and validation summary
     * @param updatedFiles non-empty map of file path to updated content
     * @return URL or identifier of the opened pull request
     */
    String openRepairPullRequest(
            String repository,
            String baseBranch,
            String repairBranch,
            String title,
            String body,
            Map<String, String> updatedFiles);
}
