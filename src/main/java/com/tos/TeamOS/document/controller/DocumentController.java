package com.tos.TeamOS.document.controller;

import com.tos.TeamOS.document.dto.CreateDocumentRequest;
import com.tos.TeamOS.document.dto.DocumentResponse;
import com.tos.TeamOS.document.dto.DocumentVersionResponse;
import com.tos.TeamOS.document.dto.UpdateDocumentRequest;
import com.tos.TeamOS.document.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping("/workspaces/{workspaceId}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse createDocument(
            @PathVariable Long workspaceId,
            @Valid @RequestBody CreateDocumentRequest request,
            Authentication authentication) {
        return documentService.createDocument(workspaceId, request, authentication.getName());
    }

    @GetMapping("/workspaces/{workspaceId}/documents")
    public List<DocumentResponse> searchDocuments(
            @PathVariable Long workspaceId,
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) String search,
            Authentication authentication) {
        return documentService.searchDocuments(workspaceId, projectId, search, authentication.getName());
    }

    @GetMapping("/documents/{documentId}")
    public DocumentResponse getDocumentById(
            @PathVariable Long documentId,
            Authentication authentication) {
        return documentService.getDocumentById(documentId, authentication.getName());
    }

    @PatchMapping("/documents/{documentId}")
    public DocumentResponse updateDocument(
            @PathVariable Long documentId,
            @Valid @RequestBody UpdateDocumentRequest request,
            Authentication authentication) {
        return documentService.updateDocument(documentId, request, authentication.getName());
    }

    @DeleteMapping("/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDocument(
            @PathVariable Long documentId,
            Authentication authentication) {
        documentService.deleteDocument(documentId, authentication.getName());
    }

    @GetMapping("/documents/{documentId}/versions")
    public List<DocumentVersionResponse> getDocumentVersions(
            @PathVariable Long documentId,
            Authentication authentication) {
        return documentService.getDocumentVersions(documentId, authentication.getName());
    }

    @PostMapping("/documents/{documentId}/versions/{versionNumber}/restore")
    public DocumentResponse restoreVersion(
            @PathVariable Long documentId,
            @PathVariable int versionNumber,
            Authentication authentication) {
        return documentService.restoreVersion(documentId, versionNumber, authentication.getName());
    }
}
