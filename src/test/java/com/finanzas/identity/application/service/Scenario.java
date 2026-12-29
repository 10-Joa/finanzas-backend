package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.CreateWorkspaceUseCase.CreateWorkspaceCommand;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.InMemoryAccountDeletionRepository;
import com.finanzas.identity.support.InMemoryInvitationRepository;
import com.finanzas.identity.support.InMemoryMembershipRepository;
import com.finanzas.identity.support.InMemoryUserRepository;
import com.finanzas.identity.support.InMemoryWorkspaceRepository;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEmailPort;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.SequentialOpaqueTokens;
import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.UsageStore;

/** Cablea en memoria todo lo necesario para probar los casos de uso de espacios, miembros e invitaciones. */
class Scenario {

    final TestClock clock = new TestClock();
    final InMemoryUserRepository users = new InMemoryUserRepository();
    final InMemoryMembershipRepository memberships = new InMemoryMembershipRepository(users);
    final InMemoryWorkspaceRepository workspaces = new InMemoryWorkspaceRepository(memberships);
    final InMemoryInvitationRepository invitations = new InMemoryInvitationRepository();
    final SequentialOpaqueTokens tokens = new SequentialOpaqueTokens();
    final RecordingEmailPort emails = new RecordingEmailPort();
    final RecordingEventPublisher events = new RecordingEventPublisher();
    final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();

    final WorkspaceAccessService access = new WorkspaceAccessService(memberships);
    final InvitationLookup lookup = new InvitationLookup(invitations, workspaces, users, tokens, clock);

    final CreateWorkspaceService createWorkspace = new CreateWorkspaceService(workspaces, memberships, tx, events, clock);
    final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    final ChangeLog changes = new ChangeLog(changeEvents, tx, clock);
    final UpdateWorkspaceSettingsService updateSettings = new UpdateWorkspaceSettingsService(access, workspaces, tx, changes);
    final ListWorkspacesService listWorkspaces = new ListWorkspacesService(workspaces);
    final GetWorkspaceService getWorkspace = new GetWorkspaceService(access, workspaces);
    final InMemoryAccountDeletionRepository deletions = new InMemoryAccountDeletionRepository();
    final LostHeirs lostHeirs = new LostHeirs(deletions, TestProperties.defaults(), clock);
    final DeletionNotices notices = new DeletionNotices(users, workspaces, emails, new EmailQuota(TestProperties.defaults(), clock, UsageStore.NONE),
            TestProperties.defaults(), clock, UsageStore.NONE);
    final ManageMembersService members = new ManageMembersService(access, memberships, tx, changes, deletions, lostHeirs, notices);
    final SpaceHandover handover = new SpaceHandover(memberships, workspaces, changes);
    final PasswordConfirmation passwords = new PasswordConfirmation(users, new com.finanzas.identity.support.FakePasswordHasher(), clock);
    final InviteMemberService invite = invite(emails);
    final ManageInvitationsService manageInvitations = new ManageInvitationsService(access, invitations, tx, clock, changes);
    final PreviewInvitationService preview = new PreviewInvitationService(lookup);
    final AcceptInvitationService accept = new AcceptInvitationService(lookup, users, memberships, invitations, workspaces, tx, clock, changes, deletions, handover, notices);
    final DeclineInvitationService decline = new DeclineInvitationService(lookup, invitations, tx, clock, changes, deletions, lostHeirs, notices);
    final ListMyInvitationsService myInvitations = new ListMyInvitationsService(users, invitations, memberships, lookup, clock);

    InviteMemberService invite(com.finanzas.identity.application.port.out.SendEmailPort emailPort) {
        return new InviteMemberService(access, memberships, invitations, workspaces, users, tokens, mail(emailPort), passwords, handover, tx,
                TestProperties.defaults(), clock, changes);
    }

    InvitationMail mail(com.finanzas.identity.application.port.out.SendEmailPort emailPort) {
        return new InvitationMail(emailPort, new EmailQuota(TestProperties.defaults(), clock, UsageStore.NONE), clock, UsageStore.NONE);
    }

    HeirInvitations heirs(com.finanzas.identity.application.port.out.SendEmailPort emailPort) {
        return new HeirInvitations(memberships, invitations, workspaces, users, tokens, mail(emailPort), TestProperties.defaults(), changes, clock);
    }

    /** Con el correo ya confirmado. */
    User user(String name, String email) {
        return users.save(User.register(new EmailAddress(email), "h", name).withEmailVerified(clock.instant())).block();
    }

    /** Crea un espacio con el caso de uso real: la persona queda como dueña. */
    Workspace ownedWorkspace(User owner, String name) {
        return createWorkspace.create(owner.id(),
                new CreateWorkspaceCommand(name, "PEN", "America/Lima", null, null, null)).block().workspace();
    }

    void join(Workspace workspace, User user, Role role) {
        memberships.save(new Membership(user.id(), workspace.id(), role)).block();
    }

    /** El token en claro sale del enlace que devuelve la invitación (a la base solo llega su hash). */
    static String tokenOf(String link) {
        return link.substring(link.indexOf("#token=") + "#token=".length());
    }
}
