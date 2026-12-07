package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.model.LintIssue;

public record IssueResponse(String message, int line, int column) {

    public static IssueResponse from(LintIssue issue) {
        return new IssueResponse(issue.getMessage(), issue.getLine(), issue.getColumn());
    }
}
