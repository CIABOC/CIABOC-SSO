# CIABOC Single Sign-On

One account for all CIABOC applications. People sign in once, see the applications they may open in a portal, and open
them without signing in again. Administrators manage everything about accounts in one place:

- **Accounts**: create them, reset passwords, switch them off, sign people out everywhere.
- **Access**: which applications each person can open, their role in each one, and single extra permissions.
- **Applications and roles**: connect applications and define their roles and permissions.
- **Overview and activity log**: who signed in, who changed what.

Connected in version 1: **Reception & Vehicle Management** (RM-VM). Every other application that supports OpenID Connect
can be added on a page, see [Connect an application](docs/connect-an-application.md).

- [Try it on a Windows PC](#try-it-on-a-windows-pc)
- [Install it on an Ubuntu server](#install-it-on-an-ubuntu-server)
- [Daily administration](#daily-administration)
- [Running the server](#running-the-server)
- [Settings](#settings)
- [Security](#security)
- [For developers](#for-developers)

## Try it on a Windows PC

You need Docker Desktop, JDK 21, Maven and Node 24, and the reception (`main` of RM-VM) in
`Documents\CIABOC\RM-VM_sso`.

```powershell
powershell -ExecutionPolicy Bypass -File start-local.ps1
```

The script writes the settings, starts everything, and shows the username and password of the first administrator.

| | Address |
|---|---|
| SSO and portal | http://localhost:9000 |
| Reception | http://localhost:5173 (its server: 8090) |

The two windows that open run the reception; close them to stop it. More options: `-SsoOnly`, `-Stop` (keeps the data),
`-Reception <folder>`.

## Install it on an Ubuntu server

Works on Ubuntu 22.04 and 24.04 with 2 GB of free memory, 5 GB of free disk space, and internet access during the
installation. Everything runs in Docker; the script installs it if it is missing.

**1. On the PC**, pack this folder and copy it to the server (PowerShell, in this folder):

```powershell
tar -czf ..\ciaboc-sso.tar.gz --exclude=.env --exclude=backups --exclude=node_modules --exclude=target --exclude=dist .
scp ..\ciaboc-sso.tar.gz USER@SERVER:
```

**2. On the server**, unpack and install it:

```bash
sudo mkdir -p /opt/ciaboc-sso
sudo tar -xzf ciaboc-sso.tar.gz -C /opt/ciaboc-sso --no-same-owner --no-same-permissions
sudo bash /opt/ciaboc-sso/deploy/install.sh
```

The script asks for the address of the server, the address of the reception, and the name of the first administrator.
At the end it shows the password for the first sign-in and two lines for the reception.

**3. Sign in** at `https://SERVER:9443` and choose your own password.

**4. Create the accounts** of the people who use the reception, before you switch the reception over. Use the **same
usernames as today**: the reception recognises them, and everybody keeps their history.

**5. Switch the reception over.** Put the two lines from step 2 into the `.env` of the reception, then start its version
with the SSO:

```bash
docker compose up -d --build
```

Its data stays. The first start adds what the SSO needs to its database.

If GitHub installs the reception on this server (workflow `cd.yml`), its settings are in `~/RM-VM_New/.env` of the account
that runs the workflow. `main` already contains the version with the SSO, and until the two lines are there every
installation by GitHub stops with "Set SSO_URL in .env". Finish steps 1 to 4, add the two lines, then start the workflow
*Deploy* on GitHub (*Actions > Deploy > Run workflow*).

**6. Trust the certificate.** Browsers warn until the certificate is installed on each computer, once: download it from
`https://SERVER:9443/certificate.crt`, open it, and choose *Install Certificate > Local Machine > Trusted Root
Certification Authorities*. If CIABOC has its own certificate, [use that one](#use-your-own-certificate) instead.

## Daily administration

Under **Administration**, for people with a role in the SSO itself:

| Role in the SSO | Can |
|---|---|
| Administrator | Everything, including other administrators |
| Account Manager | Create accounts, reset passwords, give access to applications |
| Auditor | See accounts and the activity log, change nothing |

| Task | How |
|---|---|
| New person | *Accounts > New account*: name, username, applications, role in each. Pass on the temporary password shown at the end; the person replaces it at the first sign-in |
| Other role or permission | Open the account, change it, *Save access*. The person is signed out of that application and has the new role at the next sign-in |
| Somebody leaves | Open the account, *Switch off*. All their sessions end at once. Accounts are not deleted, so old records keep their name |
| Forgotten password | Open the account, *Reset password* |
| Locked after wrong passwords | Ends by itself after 15 minutes, or open the account and *Unlock* |
| New role in an application | *Applications and roles*, choose the application, *New role* |
| New application | *Applications and roles > Connect an application* |

Have at least two administrators, so that one can help the other.

## Running the server

All commands in `/opt/ciaboc-sso`.

**Update.** Repeat step 1 of the installation, then:

```bash
sudo rm -rf /opt/ciaboc-sso/backend /opt/ciaboc-sso/frontend
sudo tar -xzf ciaboc-sso.tar.gz -C /opt/ciaboc-sso --no-same-owner --no-same-permissions
sudo bash /opt/ciaboc-sso/deploy/install.sh
```

Settings and data stay. People have to sign in to the SSO again; applications they have open keep working.

**Back up.** This saves the database into `backups/` and keeps the newest 30 files:

```bash
sudo bash deploy/backup.sh
```

For every night at 01:30, run `sudo crontab -e` and add `30 1 * * * bash /opt/ciaboc-sso/deploy/backup.sh`. Keep copies on
another computer **together with `.env`**: without the `SSO_SECRET_KEY` in it, a backup cannot be used.

**Restore.** On a new server, first copy the old `.env` into the folder and run `deploy/install.sh`. Then:

```bash
sudo docker compose stop sso
sudo docker compose exec -T db pg_restore -U ciaboc_sso -d ciaboc_sso --clean --if-exists --single-transaction < backups/FILE.dump
sudo docker compose up -d --wait
```

**Nobody can sign in as administrator.** In `.env`, enter a new `SSO_ADMIN_PASSWORD` and add `SSO_ADMIN_RESET=true`. Run
`sudo docker compose up -d --wait` and sign in with that password. Then remove `SSO_ADMIN_RESET` and run the command again.

**The server gets another address.** Change `SSO_URL` and `SITE_HOSTS` in `.env` and run `sudo docker compose up -d --wait`.
Change `SSO_URL` in the `.env` of the reception as well. If the address of the reception changes too, enter the new one in
the SSO under *Applications and roles > Reception & Vehicle Management > Connection*.

**Something does not work.** `sudo docker compose ps` shows what runs, `sudo docker compose logs --tail 100 sso` why it
does not. If changes in the SSO do not reach an application, open its page: *Connection* shows what went wrong.

### Use your own certificate

```bash
sudo docker compose cp server.crt web:/etc/nginx/certs/server.crt
sudo docker compose cp server.key web:/etc/nginx/certs/server.key
sudo docker compose exec web rm -f /etc/nginx/certs/.self-signed
sudo docker compose restart web
```

## Settings

All settings are in `.env`; [.env.example](.env.example) explains each one. After a change, run
`sudo docker compose up -d --wait`. The settings that start with `RECEPTION_` count only for the very first start; later,
change them in the administration.

| Port | For |
|---|---|
| 9443 | The SSO with HTTPS, open to the network |
| 9000 | The SSO without HTTPS, on the server itself only |
| 5434 | Its database, on the server itself only |

## Security

- Passwords are stored as BCrypt hashes. They need at least 10 characters with letters and numbers. After 5 wrong tries an
  account is locked for 15 minutes.
- A session in the SSO ends after 30 minutes without activity, and after 10 hours in any case.
- Applications receive only the role and the permissions for themselves, never a password.
- When somebody is switched off or gets another role, the SSO tells the applications at once and repeats it for 24 hours
  if one does not answer.
- Entries in the activity log cannot be changed or deleted, not even in the database.
- The key that signs the sign-ins is stored encrypted. Keep `.env` secret; on the server only `root` can read it.
- Browsers share cookies between all ports of a server. Run only applications that you trust under the same server name.

Not in version 1: a second factor for signing in, password reset by email, and accounts from Active Directory. Of these, a
second factor for administrators is the most useful next step.

## For developers

| Folder | Contents |
|---|---|
| `backend/` | Java 21, Spring Boot 4, Spring Security's authorization server, PostgreSQL 18, Flyway |
| `frontend/` | React 19, TypeScript, Tailwind, Vite. Built into the backend, so there is only one address |
| `deploy/` | Installation, backup, and nginx with HTTPS |
| `docs/` | [Connect an application](docs/connect-an-application.md) |

```bash
cd backend  && mvn verify                    # tests with a real PostgreSQL, needs Docker
cd frontend && npm ci && npm test && npm run build
```

To work on the pages, start the SSO as above, then run `npm run dev` in `frontend/` and open http://localhost:5175.
