package edu.nust.seecs.shipsafe.execution;

import java.util.Map;
import java.util.Optional;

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
     * @throws edu.nust.seecs.shipsafe.github.GitHubAdapterException if a GitHub request fails
     * @throws IllegalArgumentException if repair branch equals base branch
     * @implNote Precondition: repair branch differs from base; caller has write permission. Postcondition: returns a PR for review; base is untouched.
     */
    String openRepairPullRequest(
            String repository,
            String baseBranch,
            String repairBranch,
            String title,
            String body,
            Map<String, String> updatedFiles);

    /**
     * Looks up the commit that reached the base branch after a human merged the repair.
     *
     * @param repository repository that owns the repair PR
     * @param pullRequest URL or identifier returned when the repair PR was opened
     * @return merged commit SHA, or empty while waiting for a merge
     * @throws edu.nust.seecs.shipsafe.github.GitHubAdapterException if the repair query fails
     * @implNote Precondition: identifiers refer to the opened repair. Postcondition: returns a merge SHA only once observed.
     */
    default Optional<String> findMergedCommit(String repository, String pullRequest) {
        return Optional.empty();
    }
}
