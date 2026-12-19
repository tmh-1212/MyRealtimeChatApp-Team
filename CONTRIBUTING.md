# Contributing to MyRealtimeChatApp-Team

Thank you for contributing!

## 1. Before starting
- Work only in the team repository.
- Never modify or push directly to the main branch.
- Discuss major changes before implementation.
- Check existing issues and pull requests to avoid duplicate work.

## 2. Create a feature branch
Start from the latest main branch:

```bash
git switch main
git pull --ff-only origin main
git switch -c feature/your-feature-name
```

## 3. Development rules
- Keep changes focused on your assigned feature.
- Do not overwrite another contributor's work.
- Follow the existing project architecture and coding style.
- Do not commit generated build files or temporary files.
- Do not introduce unnecessary dependencies.
- Do not break existing features.

## 4. Security rules
Never commit:
- API keys, access tokens, passwords, or private certificates.
- Firebase private configuration files.
- Keystores or signing credentials.
- local.properties or private environment files.
- Private user data or credentials.

## 5. Testing
Before opening a pull request:
- Build the project successfully.
- Test the feature you changed.
- Regression-test related existing features.
- Include test results in your pull request.
- Report known limitations.

## 6. Pull requests
- Push your feature branch and open a PR targeting main.
- Explain what changed and why.
- Include screenshots for UI changes.
- Respond to review comments.
- Do not merge your own pull request.

## 7. Code review
- Changes require the designated Code Owner review.
- Address requested changes before merging.
- Only approved changes should be merged into main.
