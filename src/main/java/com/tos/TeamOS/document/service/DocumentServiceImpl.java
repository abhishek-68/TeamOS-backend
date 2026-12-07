package com.tos.TeamOS.document.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.model.ActivityType;
import com.tos.TeamOS.document.dto.CreateDocumentRequest;
import com.tos.TeamOS.document.dto.DocumentResponse;
import com.tos.TeamOS.document.dto.DocumentVersionResponse;
import com.tos.TeamOS.document.dto.UpdateDocumentRequest;
import com.tos.TeamOS.document.model.Document;
import com.tos.TeamOS.document.model.DocumentVersion;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.document.repository.DocumentVersionRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.event.KnowledgeIndexEvent;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class DocumentServiceImpl implements DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository versionRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public DocumentServiceImpl(
            DocumentRepository documentRepository,
            DocumentVersionRepository versionRepository,
            ProjectRepository projectRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public DocumentResponse createDocument(
            Long workspaceId,
            CreateDocumentRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        Project project = resolveProjectInWorkspace(workspaceId, request.projectId());

        Document document = new Document();
        document.setWorkspace(membership.getWorkspace());
        document.setProject(project);
        document.setCreatedBy(user);
        document.setLastEditedBy(user);
        document.setTitle(request.title().trim());
        document.setContent(request.content());
        document.setTags(request.tags());
        document.setAttachmentName(request.attachmentName());
        document.setAttachmentUrl(request.attachmentUrl());
        document.setCurrentVersion(1);

        Document saved = documentRepository.save(document);
        saveVersionSnapshot(saved, 1, "Initial version", user);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                project != null ? project.getId() : null,
                null,
                user.getId(),
                ActivityType.DOCUMENT_CREATED,
                user.getName() + " created document \"" + saved.getTitle() + "\""
        ));
        eventPublisher.publishEvent(buildDocumentVectorEvent(saved));

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentResponse> searchDocuments(
            Long workspaceId,
            Long projectId,
            String search,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        getMembership(workspaceId, user.getId());

        String normalizedSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        return documentRepository.searchWorkspaceDocuments(workspaceId, projectId, normalizedSearch)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentResponse getDocumentById(Long documentId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Document document = findDocumentOrThrow(documentId);
        getMembership(document.getWorkspace().getId(), user.getId());
        return toResponse(document);
    }

    @Override
    @Transactional
    public DocumentResponse updateDocument(
            Long documentId,
            UpdateDocumentRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Document document = findDocumentOrThrow(documentId);
        Long workspaceId = document.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        if (request.title() == null
                && request.content() == null
                && request.tags() == null
                && request.attachmentName() == null
                && request.attachmentUrl() == null
                && request.projectId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide at least one field to update");
        }

        boolean contentOrTitleUpdated = false;
        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document title cannot be blank");
            }
            document.setTitle(request.title().trim());
            contentOrTitleUpdated = true;
        }
        if (request.content() != null) {
            if (request.content().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document content cannot be blank");
            }
            document.setContent(request.content());
            contentOrTitleUpdated = true;
        }
        if (request.tags() != null) document.setTags(request.tags());
        if (request.attachmentName() != null) document.setAttachmentName(request.attachmentName());
        if (request.attachmentUrl() != null) document.setAttachmentUrl(request.attachmentUrl());
        if (request.projectId() != null) {
            document.setProject(resolveProjectInWorkspace(workspaceId, request.projectId()));
        }

        document.setLastEditedBy(user);
        if (contentOrTitleUpdated) {
            int nextVersion = document.getCurrentVersion() + 1;
            document.setCurrentVersion(nextVersion);
            String summary = request.changeSummary() != null && !request.changeSummary().isBlank()
                    ? request.changeSummary().trim()
                    : "Updated to version " + nextVersion;
            saveVersionSnapshot(document, nextVersion, summary, user);
        }

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                document.getProject() != null ? document.getProject().getId() : null,
                null,
                user.getId(),
                ActivityType.DOCUMENT_UPDATED,
                user.getName() + " updated document \"" + document.getTitle() + "\" (v" + document.getCurrentVersion() + ")"
        ));
        eventPublisher.publishEvent(buildDocumentVectorEvent(document));

        return toResponse(document);
    }

    @Override
    @Transactional
    public void deleteDocument(Long documentId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Document document = findDocumentOrThrow(documentId);
        Long workspaceId = document.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());

        boolean isAdminOrOwner = membership.getRole() == WorkspaceRole.OWNER
                || membership.getRole() == WorkspaceRole.ADMIN;
        boolean isCreator = document.getCreatedBy().getId().equals(user.getId());
        if (!isAdminOrOwner && !isCreator) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only workspace admins, owners, or the document creator can delete this document"
            );
        }

        Long projectId = document.getProject() != null ? document.getProject().getId() : null;
        String title = document.getTitle();

        versionRepository.deleteByDocumentId(documentId);
        documentRepository.delete(document);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                projectId,
                null,
                user.getId(),
                ActivityType.DOCUMENT_DELETED,
                user.getName() + " deleted document \"" + title + "\""
        ));
        eventPublisher.publishEvent(KnowledgeIndexEvent.remove(KnowledgeSourceType.DOCUMENT, documentId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentVersionResponse> getDocumentVersions(Long documentId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Document document = findDocumentOrThrow(documentId);
        getMembership(document.getWorkspace().getId(), user.getId());

        return versionRepository.findByDocument_IdOrderByVersionNumberDesc(documentId)
                .stream()
                .map(this::toVersionResponse)
                .toList();
    }

    @Override
    @Transactional
    public DocumentResponse restoreVersion(Long documentId, int versionNumber, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Document document = findDocumentOrThrow(documentId);
        Long workspaceId = document.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        DocumentVersion targetVersion = versionRepository
                .findByDocument_IdAndVersionNumber(documentId, versionNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Document version not found"
                ));

        int nextVersion = document.getCurrentVersion() + 1;
        document.setTitle(targetVersion.getTitle());
        document.setContent(targetVersion.getContent());
        document.setLastEditedBy(user);
        document.setCurrentVersion(nextVersion);

        saveVersionSnapshot(document, nextVersion, "Restored from version " + versionNumber, user);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                document.getProject() != null ? document.getProject().getId() : null,
                null,
                user.getId(),
                ActivityType.DOCUMENT_UPDATED,
                user.getName() + " restored document \"" + document.getTitle() + "\" to v" + versionNumber
        ));
        eventPublisher.publishEvent(buildDocumentVectorEvent(document));

        return toResponse(document);
    }

    private KnowledgeIndexEvent buildDocumentVectorEvent(Document document) {
        Long projectId = document.getProject() != null ? document.getProject().getId() : null;
        String tags = document.getTags() != null ? document.getTags() : "";
        String content = "Document " + document.getTitle() + " Tags: " + tags + " " + document.getContent();
        return KnowledgeIndexEvent.upsert(
                document.getWorkspace().getId(),
                projectId,
                KnowledgeSourceType.DOCUMENT,
                document.getId(),
                document.getTitle(),
                content
        );
    }

    private void saveVersionSnapshot(Document document, int versionNumber, String changeSummary, AppUser editor) {
        DocumentVersion version = new DocumentVersion();
        version.setDocument(document);
        version.setVersionNumber(versionNumber);
        version.setTitle(document.getTitle());
        version.setContent(document.getContent());
        version.setChangeSummary(changeSummary);
        version.setEditedBy(editor);
        versionRepository.save(version);
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private WorkspaceMember getMembership(Long workspaceId, Long userId) {
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found"));
    }

    private void requireWritePermission(WorkspaceMember member) {
        if (member.getRole() == WorkspaceRole.VIEWER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Viewers cannot modify documents");
        }
    }

    private Document findDocumentOrThrow(Long documentId) {
        return documentRepository.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
    }

    private Project resolveProjectInWorkspace(Long workspaceId, Long projectId) {
        if (projectId == null) return null;
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        if (!project.getWorkspace().getId().equals(workspaceId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project does not belong to this workspace");
        }
        return project;
    }

    private DocumentResponse toResponse(Document document) {
        return new DocumentResponse(
                document.getId(),
                document.getWorkspace().getId(),
                document.getProject() != null ? document.getProject().getId() : null,
                document.getProject() != null ? document.getProject().getName() : null,
                document.getCreatedBy().getId(),
                document.getCreatedBy().getName(),
                document.getLastEditedBy().getId(),
                document.getLastEditedBy().getName(),
                document.getTitle(),
                document.getContent(),
                document.getTags(),
                document.getAttachmentName(),
                document.getAttachmentUrl(),
                document.getCurrentVersion(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );
    }

    private DocumentVersionResponse toVersionResponse(DocumentVersion version) {
        return new DocumentVersionResponse(
                version.getId(),
                version.getDocument().getId(),
                version.getVersionNumber(),
                version.getTitle(),
                version.getContent(),
                version.getChangeSummary(),
                version.getEditedBy().getId(),
                version.getEditedBy().getName(),
                version.getCreatedAt()
        );
    }
}
