package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.Language;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Los correos en inglés de Estados Unidos: escritos así, no traducidos palabra por palabra. */
final class EnglishEmails implements EmailTexts {

    private static final String HELLO = "Hi,";
    private static final String NOT_EXPECTED = "If you weren’t expecting this invitation, you can ignore this email.";

    @Override
    public EmailMessage passwordReset(String to, String link, Duration validFor) {
        return build(to, "Reset your password",
                "We got a request to reset your password. Use this link to choose a new one. It expires in " + text(validFor) + " and works only once.",
                "Reset my password", link, "If this wasn’t you, ignore this email. Your password won’t change.");
    }

    @Override
    public EmailMessage verification(String to, String link, Duration validFor) {
        return build(to, "Confirm your email",
                "Someone created a Finanzas account with this email address. If it was you, confirm it with this link. It expires in " + text(validFor) + ".",
                "Confirm my email", link, "If this wasn’t you, ignore this email and don’t click the button.");
    }

    @Override
    public EmailMessage invitation(String to, String inviter, String workspace, Role role, String link) {
        String label = role == Role.EDITOR ? "an editor (can add and edit)" : "a viewer (can only view)";
        return build(to, inviter + " invited you to “" + workspace + "”",
                inviter + " invited you to join “" + workspace + "” on Finanzas as " + label
                        + ". Use this link to accept or decline. It expires in 7 days and works only once.",
                "View invitation", link, NOT_EXPECTED);
    }

    @Override
    public EmailMessage ownerInvitation(String to, String owner, List<String> spaces, List<String> already, LocalDate day, String link) {
        String them = (spaces.size() > 1 ? "the spaces " : "the space ") + join(spaces);
        String what = day == null
                ? owner + " wants to transfer " + them + " on Finanzas to you. If you accept, you’ll become the owner right away, with everything in "
                        + (spaces.size() > 1 ? "them" : "it") + ". Use this link to accept or decline. It expires in 7 days and works only once."
                : owner + " is deleting their Finanzas account and wants you to take over " + them + ". If you accept, you’ll join as an editor and become the owner on "
                        + text(day) + ", unless they change their mind. Use this link to accept or decline before that day. It works only once."
                        + (already.isEmpty() ? "" : " On that same day you’ll also become the owner of " + join(already)
                                + ", where you’re already a member. You don’t need to do anything for " + (already.size() > 1 ? "those." : "that one."));
        return build(to, owner + " wants to transfer " + join(Stream.concat(spaces.stream(), already.stream()).toList()) + " to you", what,
                "View invitation", link, NOT_EXPECTED);
    }

    @Override
    public EmailMessage ownerFound(String to, String heir, List<String> spaces, LocalDate day, String link) {
        String names = join(spaces);
        return build(to, heir + " agreed to take over " + names,
                heir + " accepted your invitation. " + (day == null
                        ? "They now own " + names + ", and you’ve left the space. Nothing was deleted."
                        : "They’ll become the owner of " + names + " on " + text(day) + ", when your account is deleted."),
                "Open Finanzas", link, "There’s nothing else you need to do.");
    }

    @Override
    public EmailMessage accountDeletion(String to, LocalDate day, String link) {
        String date = text(day);
        return build(to, "Your account will be deleted on " + date,
                "You asked us to delete your Finanzas account. It will be deleted on " + date + ". We’ve signed you out on all your devices. "
                        + "If you change your mind, sign in with your email and password before that day to restore it. Everything will be just as you left it.",
                "Restore my account", link, "If this wasn’t you, restore your account and change your password.");
    }

    @Override
    public EmailMessage accountDeletionReminder(String to, LocalDate day, String link) {
        String date = text(day);
        return build(to, "Reminder: your account will be deleted on " + date,
                "Your Finanzas account and everything in it will be deleted on " + date + ". After that, we won’t be able to bring it back. "
                        + "If you’d like to keep it, sign in with your email and password before that day.",
                "Restore my account", link, "If you still want to delete it, there’s nothing you need to do.");
    }

    @Override
    public EmailMessage newOwner(String to, String owner, List<String> spaces, LocalDate day, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return build(to, owner + " will transfer " + names + " to you",
                owner + " is deleting their Finanzas account and chose you to take over " + (many ? "the spaces " : "the space ") + names
                        + ". You’ll become the owner on " + text(day) + ", unless they change their mind. You don’t need to do anything.",
                many ? "View spaces" : "View space", link,
                many ? "If you don’t want one of them, leave it from Settings before that day." : "If you don’t want it, leave the space from Settings before that day.");
    }

    @Override
    public EmailMessage released(String to, String owner, boolean recovered, List<String> spaces, String link) {
        String names = join(spaces);
        return build(to, names + " won’t be transferred to you",
                (recovered ? owner + " restored their Finanzas account and is keeping " + names : owner + " made a different choice for " + names)
                        + ". You won’t become the owner on the date we told you.",
                "Open Finanzas", link,
                "You don’t need to do anything. If you were already in the space, your role stays the same. If you had a pending invitation, it no longer works.");
    }

    @Override
    public EmailMessage heirLeft(String to, String heir, HeirLoss why, List<String> spaces, LocalDate day, boolean postponed, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return build(to, "Choose someone else for " + names,
                "When you asked to delete your account, you chose " + heir + " to take over " + (many ? "the spaces " : "the space ") + names + ", but they "
                        + reason(why, many) + ". If you don’t choose someone else, " + (many ? "they’ll" : "the space will") + " be deleted for everyone on " + text(day) + ".",
                "Choose someone else", link, postponed
                        ? "There wasn’t much time left, so we moved your account deletion to that day to give you time to choose."
                        : "Your account deletion date hasn’t changed.");
    }

    private static String reason(HeirLoss why, boolean many) {
        return switch (why) {
            case LEFT -> many ? "left" : "left the space";
            case DECLINED -> "declined the invitation";
            case ALSO_LEAVING -> "are deleting their account too";
        };
    }

    /** “A,” “B,” and “C”: en Estados Unidos la coma va dentro de las comillas. */
    private static String join(List<String> spaces) {
        int last = spaces.size() - 1;
        if (last == 0) {
            return "“" + spaces.getFirst() + "”";
        }
        if (last == 1) {
            return "“" + spaces.getFirst() + "” and “" + spaces.getLast() + "”";
        }
        return String.join(" ", spaces.subList(0, last).stream().map(name -> "“" + name + ",”").toList()) + " and “" + spaces.get(last) + "”";
    }

    private static String text(LocalDate day) {
        return day.format(DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.US));
    }

    private static String text(Duration validFor) {
        long minutes = validFor.toMinutes();
        if (minutes % 60 != 0) {
            return minutes == 1 ? "1 minute" : minutes + " minutes";
        }
        return minutes == 60 ? "1 hour" : minutes / 60 + " hours";
    }

    private static EmailMessage build(String to, String subject, String body, String action, String link, String note) {
        return EmailLayout.build(Language.ENGLISH, to, subject, HELLO, body, action, link, note);
    }
}
