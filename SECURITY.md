# Security

Azzroid is alpha software, and nobody independent has reviewed it. Only open apps that you would trust on a phone.

## What it promises

- An app reaches only the files in its own folder, `~/.local/share/azzroid/PACKAGE`.
- It reaches the network only if its manifest asks for that, and with `--offline` nothing but this computer.
- A damaged or hostile APK, web page or server may end the app, but not get out of it.

A way around one of these is a security problem.

## What it does not do yet

- **It does not check who signed an APK.** One that takes the package name of another app gets that app's files.
- An app may use as much memory and processor time as it wants.
- It adds no protection of the system's own, such as seccomp or a user of its own for each app: a mistake in Azzroid that lets an app out gives it all that you may do.

## Report a problem

Please do not open a public issue for a security problem. Use [Report a vulnerability](https://github.com/dypras666/Azzroid/security/advisories/new)
instead: only you and the maintainer can read what you write there. Tell us

- the commit, and whether it ran on SigerOS, on another Linux or on macOS
- what somebody could do with the problem
- the steps that show it, with the APK or its source if you may share it

Only the newest version gets repaired. There are no releases yet, so for now that is the `main` branch.
