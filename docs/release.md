# Release

1. In [`CHANGELOG.md`](../CHANGELOG.md) replace "not published yet" by the date and merge it.
2. Tag the commit on `main` and push the tag:

   ```bash
   git tag v1.0.0 origin/main && git push origin v1.0.0
   ```

3. The workflow `Release` takes the version from the tag, runs all tests and publishes
   - the image `ghcr.io/cucumber405d/charon-mcp:1.0.0` (`linux/amd64`),
   - a GitHub release with the jar and `openapi.yaml`.
4. The image is public at once. Check it without a login: `docker logout ghcr.io`, then
   `docker pull ghcr.io/cucumber405d/charon-mcp:1.0.0`.
5. Raise the version of the sources: `./mvnw versions:set -DnewVersion=1.1.0-SNAPSHOT -DgenerateBackupPoms=false`, the default of
   `CHARON_VERSION` in `compose.yaml`, and the versions in `README.md` and `docs/start.md`.

A tag such as `v1.0.0-rc.1` gives a pre-release; use one to try the workflow. A published image can be used at once:
`CHARON_VERSION=1.0.0 docker compose up -d --wait`.

If the tests fail, nothing is published: delete the tag, correct the error, tag again.
