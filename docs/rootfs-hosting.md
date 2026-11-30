# Hosting the Intelli Linux rootfs yourself

The app's **Full environment** (the ~400 MB Linux rootfs used by the terminal, agents and the Ubuntu chroot) is not built by Gradle. It is downloaded as a release asset. In the original source those assets live in the upstream project's release, so a fork still depends on the upstream account.

This guide moves them to your own GitHub release (and optionally Hugging Face).

## What is downloaded

| CPU | Asset | Size | SHA-256 |
| --- | --- | --- | --- |
| arm64 | `bootrapz_2026-11-19.zip` | 400,054,861 B | `1fbf9c908375184a8c33c1ea6defbe9f74291488efee74f2760a08604a6f354b` |
| x86_64 | `bootrapz_x86_64_2026-11-20.zip` | 419,473,812 B | `efa5a6a098548444e7bc33e5e78bafa4389c27e923a4b9546c7ed5f119890e3b` |

The SHA-256 is checked by the app before it unpacks a download, so the files must stay byte-for-byte identical.

## 1. Run the migration script

```sh
# from the repository root
scripts/migrate_rootfs.sh
```

The script:

1. downloads both zips from the upstream release,
2. verifies their SHA-256,
3. creates the `rootfs-v2` release in `spidertox/Intelli` (as a pre-release, so it never becomes the "Latest" app release),
4. uploads both assets with the same file names.

Requirements: `gh` logged in (`gh auth login`), `curl`, `sha256sum`.

If the files are already on disk, skip the download:

```sh
scripts/migrate_rootfs.sh --skip-download
```

## 2. Point the app at your release

```sh
scripts/migrate_rootfs.sh --update-code
```

This rewrites the two GitHub URLs in `app/src/main/java/ai/intelli/data/local/LocalEnvironmentManager.kt`:

- `HARDCODED_ROOTFS_URL`
- `GITHUB_ROOTFS_PAGE`

The SHA-256 values stay the same. Commit the change and bump `version.json` so a release ships it.

## 3. Optional: Hugging Face mirror (arm64 only)

The arm64 build offers a Hugging Face mirror. To host it yourself:

```sh
pip install -U huggingface_hub
huggingface-cli login
huggingface-cli upload spidertox/rootfs-v2 bootrapz_2026-11-19.zip
```

Then update these two values in the same Kotlin file:

- `HUGGINGFACE_ROOTFS_URL` → `https://huggingface.co/datasets/spidertox/rootfs-v2/resolve/main/bootrapz_2026-11-19.zip`
- `HUGGINGFACE_ROOTFS_PAGE` → `https://huggingface.co/datasets/spidertox/rootfs-v2/tree/main`

Until the dataset exists, leave the Hugging Face values pointing at the upstream copy or remove `HUGGING_FACE` from `ROOTFS_MIRRORS` for arm64.

## 4. Verify

1. Install a build with the new URLs.
2. On a clean install choose **Full environment** and let it download.
3. The install log must show the new host and the SHA-256 check passing.

## Notes

- `rootfs-v2` is a fixed tag. Re-uploading changed files with the same names would break the SHA-256 check for existing builds; publish a new tag (for example `rootfs-v3`) and update `HARDCODED_ROOTFS_TAG` instead.
- The x86_64 build only uses GitHub (no Hugging Face mirror).
- `LocalEnvironmentManager.kt` also has a small "base minimum" bootstrap; it is built into the APK and is unaffected by this migration.
