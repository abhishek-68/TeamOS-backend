package com.tos.TeamOS.document.service;

import com.tos.TeamOS.document.dto.CreateDocumentRequest;
import com.tos.TeamOS.document.dto.DocumentResponse;
import com.tos.TeamOS.document.dto.DocumentVersionResponse;
import com.tos.TeamOS.document.dto.UpdateDocumentRequest;

import java.util.List;

public interface DocumentService {

    DocumentResponse createDocument(Long workspaceId, CreateDocumentRequest request, String authenticatedEmail);

    List<DocumentResponse> searchDocuments(
            Long workspaceId, Long projectId, String search, String authenticatedEmail);

    DocumentResponse getDocumentById(Long documentId, String authenticatedEmail);

    DocumentResponse updateDocument(Long documentId, UpdateDocumentRequest request, String authenticatedEmail);

    void deleteDocument(Long documentId, String authenticatedEmail);

    List<DocumentVersionResponse> getDocumentVersions(Long documentId, String authenticatedEmail);

    DocumentResponse restoreVersion(Long documentId, int versionNumber, String authenticatedEmail);
}
