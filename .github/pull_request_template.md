## Summary

<!-- What does this PR do? Keep it short. -->

## Related issue

Closes #<!-- issue number, if applicable -->

## Changes

<!-- Optional: key changes, decisions, migration/deployment notes. Delete if trivial. -->

## Type of change

- [ ] Bug fix
- [ ] New feature
- [ ] Refactoring / chore (no functional change)
- [ ] CI / build (workflows, Dockerfile, tooling)
- [ ] Documentation

## Checklist

- [ ] Full build with all tests passes — `mvn verify` (backend-only: `mvn verify -Dskip.frontend=true`, frontend-only: `cd frontend && npm run typecheck && npm test`; for docs/CI-only changes mark N/A and say why)
- [ ] New or updated tests cover the change (mark N/A if not applicable)
- [ ] User-facing strings exist in both languages — `frontend/src/i18n/{de,en}/`, backend via `i18n/Messages` (mark N/A if none)
- [ ] `backlog.md` updated (status + checklists) if this completes a backlog item (mark N/A otherwise)
- [ ] No secrets, credentials, or `.env` files included
- [ ] PR title follows [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `chore:`, etc.)
