# Putting PlaceHub live on placements.pccoepune.org

This folder runs the whole portal on one Linux server with Docker:

| Container | What it does |
|---|---|
| `web` | nginx: HTTPS, security headers, serves the app, forwards `/api` to the backend |
| `backend` | Spring Boot API (production settings, refuses to start with unsafe settings) |
| `db` | MySQL 8.4, private network only, never reachable from outside |
| `certbot` | Renews the Let's Encrypt certificate automatically |
| `backup` | Run daily by a timer: encrypted database + documents backup |

Everything below was tested end to end: build, MySQL with the full demo data, HTTPS through nginx with
the security headers on every page (no blocked content), document upload and preview, a full backup,
wiping every volume, and restoring from the encrypted backup.

---

## 1. What to ask college IT for

| Item | Details |
|---|---|
| A server | Ubuntu 24.04 LTS, **4 vCPU, 8 GB RAM, 100 GB SSD** is comfortable for ~5,000 students. A campus VM or a cloud VM in Mumbai (ap-south-1 / asia-south1) both work. |
| A public IP and DNS | An `A` record: `placements.pccoepune.org → <server IP>`. |
| Firewall | Open **80** and **443** to everyone, **22** (SSH) only from the college network or a VPN. Nothing else. |
| ERP API access | The portal checks student passwords and reads CGPA/backlogs from the ERP. See section 6. **Required.** |
| An email account | e.g. `placements@pccoepune.org`, used to send login codes and alerts. See section 5. |
| Somewhere off the server for backups | A college NAS, a second server, or cloud storage. See section 7. |

## 2. Install Docker on the server

```bash
sudo apt update && sudo apt -y upgrade
sudo apt -y install ca-certificates curl unattended-upgrades
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER      # log out and back in after this
sudo dpkg-reconfigure -plow unattended-upgrades   # automatic security updates for the OS
```

Copy the project to `/opt/placehub` (for example `git clone`, or `scp` the zip and unzip it there).
If the files passed through Windows on the way, fix line endings and permissions once:

```bash
cd /opt/placehub/deploy
sed -i 's/\r$//' scripts/*.sh .env.example systemd/*
chmod +x scripts/*.sh
```

## 3. Configure

```bash
cd /opt/placehub/deploy
./scripts/init-env.sh        # creates .env with new random secrets, prints the first admin password
nano .env                    # fill in SMTP_PASSWORD, APP_ERP_*, BACKUP_AGE_RECIPIENTS, GOOGLE_CLIENT_ID
```

`init-env.sh` prints `APP_STORAGE_KEY`'s warning for a reason: **uploaded documents are encrypted with
that key**. Write it down and keep it with the backup key (section 7). Without it, backups of the
documents cannot be read.

The server checks `.env` at start-up and refuses to run, with a list of what to fix, if any of these is wrong:
development secrets still in use, no `https` address, no mail server, a weak database password,
or the demo ERP (where every student's password is `student123`).

## 4. Start and get the certificate

```bash
docker compose up -d --build         # first build takes 5–10 minutes
docker compose ps                    # all services "running", backend and db "healthy"
./scripts/get-certificate.sh         # once DNS points here; renewals are automatic afterwards
```

Until the certificate is issued, nginx uses a temporary self-signed one, so the browser shows a warning.
If college IT already has a certificate for `*.pccoepune.org`, put `fullchain.pem` and `privkey.pem` in
`deploy/certs/college/`, skip `get-certificate.sh`, and run `docker compose restart web`.

**First sign-in:** open `https://placements.pccoepune.org/login?as=staff`, sign in as `placement.officer`
with the password `init-env.sh` printed. You must set up an authenticator app and save the backup codes.
Then:

1. Remove the `APP_BOOTSTRAP_ADMIN_PASSWORD` line from `.env` (it is only used when there is no admin).
2. Create the other placement officers and coordinators under **Settings → Staff accounts**.
3. Set the placement policy, mailbox import and college logo under **Settings**.

There is no demo data in production. `admin / admin123` and the other demo accounts do not exist.

## 5. Email from the college domain (SPF, DKIM, DMARC)

Students get their login codes by email, so mail must reach the inbox. If `pccoepune.org` email is
on Google Workspace (you sign in to college mail through Gmail), set it up like this:

**a. A sending account.** Create `placements@pccoepune.org` (or use the T&P office account). Turn on
2-Step Verification for it, create an **App Password**, and put it in `.env`:

```
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USERNAME=placements@pccoepune.org
SMTP_PASSWORD=<16-character app password>
APP_MAIL_FROM=placements@pccoepune.org
```

**b. SPF.** The domain probably already has an SPF record. Check it:
`nslookup -type=txt pccoepune.org`. There must be **exactly one** record starting with `v=spf1`, and it
must contain `include:_spf.google.com`, for example:

```
pccoepune.org.  TXT  "v=spf1 include:_spf.google.com ~all"
```

Do not add a second `v=spf1` record; edit the existing one. Mail goes out through Google's servers,
so the portal server's IP does not need to be in SPF.

**c. DKIM** (a Workspace super admin does this):

1. Admin console → **Apps → Google Workspace → Gmail → Authenticate email**.
2. Choose `pccoepune.org`, key length **2048**, click **Generate new record**.
3. Add the TXT record it shows at your DNS host. The name is `google._domainkey` and the value
   starts with `v=DKIM1; k=rsa; p=`.
4. Wait until the record resolves (`nslookup -type=txt google._domainkey.pccoepune.org`), then go
   back and click **Start authentication**. It can take up to 48 hours for Google to show it as working.

If DKIM is already "Authenticating email" for the domain, there's nothing to do.

**d. DMARC.** Start by only collecting reports:

```
_dmarc.pccoepune.org.  TXT  "v=DMARC1; p=none; rua=mailto:dmarc-reports@pccoepune.org"
```

After 2–4 weeks with no unexpected senders in the reports, change `p=none` to `p=quarantine`.
If the college already has a DMARC record, leave it as it is.

**e. Check it.** Trigger a login code to a personal Gmail address, open the message, choose
**Show original**: SPF, DKIM and DMARC should all say `PASS`.

**Sending limits.** A Google Workspace account can send about 2,000 messages a day (counted over a
rolling 24 hours), and the account is blocked from sending for up to a day if it goes over. PlaceHub sends
one email per student per alert, so a new drive announced to a 1,500-student batch uses most of a day's
quota. If you regularly need more, ask the Workspace admin to set up Google's **SMTP relay service**
(`smtp-relay.gmail.com`, which has its own limits, allowing the server's IP), or use a transactional email
provider. Phone push and in-app notifications are not affected by these limits.

## 6. College ERP connection

Students sign in with their ERP PRN and password the first time (after that, Google sign-in also works),
and their CGPA, backlogs and branch are refreshed from the ERP at each sign-in. College IT needs to
provide two HTTPS endpoints, protected by an API key sent in the `X-API-Key` header:

| Request | Answer |
|---|---|
| `POST {APP_ERP_BASE_URL}/auth/student` with `{"prn": "...", "password": "..."}` | `200` + student JSON if correct, `401` if wrong |
| `GET {APP_ERP_BASE_URL}/students/{prn}` | `200` + student JSON |

Student JSON fields: `prn, name, email, mobile, college, department, course, currentYear, passoutYear,
batch, cgpa, percentage, totalBacklogs, activeBacklogs, diplomaHolder, gender, photoUrl`.
The paths can be changed with `APP_ERP_LOGIN_PATH` / `APP_ERP_PROFILE_PATH` in `.env`.

If the ERP is down or slow (more than 10 seconds), students see "The college ERP is not responding right
now…" and the attempt does not count towards their lockout.

## 7. Backups

Every night at 02:30 the server makes one encrypted file containing the database and all uploaded
documents. It is encrypted with [age](https://age-encryption.org) to a **public** key. The server never has
the private key, so someone who steals the server or the backup disk cannot read the backups.

**a. Make the key pair (once, on a trusted PC, not the server):**

```bash
./scripts/make-backup-key.sh          # writes backup-key.txt, prints the public key (age1...)
```

Put the `age1…` line in `.env` as `BACKUP_AGE_RECIPIENTS`. Then print `backup-key.txt` and copy it to two
USB drives kept in the T&P office safe, **together with `APP_STORAGE_KEY` from `.env`**. Delete it from the
PC. You can list two public keys separated by a comma (for example the TPO's and the principal's), so
either private key can restore.

**b. Turn on the daily timer:**

```bash
sudo cp systemd/placehub-backup.* /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now placehub-backup.timer
./scripts/backup.sh                    # make the first one now
ls -lh /var/backups/placehub/daily/
```

Daily backups are kept 30 days and the first backup of each month for 12 months (`BACKUP_KEEP_DAYS`,
`BACKUP_KEEP_MONTHS`).

**c. Copy them off the server.** A backup on the same disk doesn't survive a disk failure. Copy
`/var/backups/placehub` to the college NAS or another server every night, for example with a second
timer running `rsync -a /var/backups/placehub/ backup@nas.pccoepune.org:placehub/`. The files are
already encrypted, so any storage is fine.

**d. Restore** (also practise this once a term on a spare machine):

```bash
./scripts/restore.sh /var/backups/placehub/daily/placehub_2026-11-15_0230.tar.age /path/to/backup-key.txt
```

It asks you to type `RESTORE`, stops the site, checks the files' checksums, loads the database and
documents, and starts the site again.

## 8. Day-to-day

| Task | Command (in `/opt/placehub/deploy`) |
|---|---|
| Status | `docker compose ps` |
| Logs | `docker compose logs -f backend` (or `web`, `db`) |
| Install a new version | copy the new code over, then `./scripts/update.sh` (backs up first) |
| Restart | `docker compose restart backend` |
| Uptime monitor | point any free monitor (UptimeRobot, etc.) at `https://placements.pccoepune.org/api/public/health` |

Logs are rotated automatically (5 × 10 MB per container).

### Health checks and problem alerts

Every 10 minutes the portal checks itself and shows the result under **Settings → System health**. When a check
turns red, the addresses in `APP_ALERT_EMAILS` (or every admin account with an email address) get an email, again
every 12 hours while it lasts, and once more when it's fixed. The admin dashboard shows a red banner meanwhile.

| Check | Turns red when |
|---|---|
| Backups | the newest file in `BACKUP_DIR/daily` is more than 26 hours old (timer off, disk full, key missing…) |
| Server errors | 20 or more failed requests (HTTP 5xx) in 15 minutes |
| Disk space | less than 1 GB or 5% free |
| Email delivery | the mail server keeps refusing mail (wrong app password, account blocked) |
| Email allowance | 95% of the daily limit is used (only login codes still go out) |
| HTTPS certificate | the temporary self-signed certificate is in use, or the real one expires within 7 days |
| Database | it doesn't answer |

Use **Send a test alert** on that page once after going live, to confirm the emails arrive.

The portal can't email anyone if the whole server is down, so also set up a free **outside monitor**: create an
HTTP(S) monitor in UptimeRobot (or similar) for `https://placements.pccoepune.org/api/public/health`, checking every
5 minutes, with email/SMS alerts to the T&P office. It answers `{"status":"UP"}` when everything is fine.

### Automatic checks on GitHub

If the code is kept on GitHub, `.github/workflows/ci.yml` runs on every push and pull request: all backend tests,
the app started on a real MySQL 8.4 with every database version and the demo data, the frontend build, and the four
Docker images (the code runner is also started and tried in all four languages). Only install versions with a green tick (**Actions** tab on GitHub).

### Coding practice (the code runner)

The `runner` container runs students' code for **Prep hub → Coding**. It starts with the rest and needs no setup:
`scripts/init-env.sh` creates `CODE_RUNNER_TOKEN`, and `scripts/update.sh` adds it to an older `.env`. It has no
internet access and only the backend can talk to it. It uses up to 1 CPU and 1 GB of memory and runs four submissions
at a time; a busy moment shows students "The code runner is busy. Try again in a moment." To see it working:
`docker compose logs runner` and, in the portal, **Prep hub → Coding problems → Edit → Save and check**.
If coding practice isn't wanted, `docker compose stop runner`: the pages then say running code isn't set up.

## 9. Optional settings

- **Google sign-in:** create an OAuth "Web application" client in Google Cloud Console, add
  `https://placements.pccoepune.org` as an authorised JavaScript origin, and put the client ID in
  `GOOGLE_CLIENT_ID`.
- **WhatsApp alerts:** `APP_WHATSAPP_*` (see the main README, "WhatsApp alerts").
- **Push notifications** work automatically once the site is on HTTPS.

## 10. Go-live checklist

- [ ] DNS `A` record points to the server; ports 80/443 open, 22 restricted
- [ ] `.env` filled in; `docker compose ps` shows everything healthy
- [ ] Real certificate installed (browser shows the padlock, no warning)
- [ ] First admin signed in with an authenticator app; `APP_BOOTSTRAP_ADMIN_PASSWORD` removed
- [ ] A test student can sign in with their ERP password
- [ ] Login code email arrives in the inbox; SPF/DKIM/DMARC all `PASS`
- [ ] Backup key and `APP_STORAGE_KEY` printed and stored in the safe; backup timer on; first backup made
- [ ] Backups copied off the server every night
- [ ] One test restore done on a spare machine
- [ ] Uptime monitor set up on `/api/public/health`
- [ ] **Settings → System health** all green (or explained); **Send a test alert** received

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `backend` keeps restarting, log says "Refusing to start in production" | Fix the listed `.env` items, then `docker compose up -d` |
| Browser warns about the certificate | `get-certificate.sh` not run yet, or DNS doesn't point here yet |
| `get-certificate.sh` fails | Port 80 must be reachable from the internet and DNS must already point to the server |
| Students: "ERP is not responding" | Check `APP_ERP_BASE_URL` / `APP_ERP_API_KEY`; the server must be able to reach the ERP |
| Login codes not arriving | `docker compose logs backend \| grep -i mail`; check the app password and the sending limit |
| Documents show "File not found" and the log says "could not be decrypted" | `APP_STORAGE_KEY` was changed: put back the original key |
| `502 Bad Gateway` | Backend is still starting (first start takes up to a minute) or has stopped: check its logs |
