# SonarQube for the static security analysis

SonarQube Community Build in a laboratory **of its own**, not the one of QA or production. It is
loaded by hand, once per laboratory: one EC2 with a static address, PostgreSQL and HTTPS, all in
`compose.yml`. The quality gate lives in [`quality-gate.json`](quality-gate.json).

## Load it in a new laboratory

1. Open the CloudShell of the laboratory of the analysis:
   - In AWS Academy, open the Learner Lab of that laboratory and press **Start Lab**.
   - When the dot beside **AWS** turns green, press **AWS**: the AWS console opens.
   - Check that the region, at the top right, is **us-east-1**.
   - Press the **`>_`** icon of the top bar, or search for `CloudShell`, and wait for the prompt.
2. Paste this in CloudShell. It downloads only this folder and creates the server:

   ```sh
   git clone --depth 1 --filter=blob:none --sparse \
     https://github.com/MentoraPredict/mentorapredict-services.git
   cd mentorapredict-services
   git sparse-checkout set infra/sonarqube
   bash infra/sonarqube/create-ec2.sh
   ```

3. In **EC2 > the instance > Connect > Session Manager**:

   ```sh
   cloud-init status --wait
   sudo /opt/mentora/infra/sonarqube/start.sh
   ```

   It takes a few minutes. It prints the address and a token, **shown only once**. The same token
   serves both repositories. Its last line must be `Cyclomatic complexity limit loaded.`

4. In GitHub, under **Settings > Environments**, open `MOD-A-QA`, `MOD-B-QA` or `MOD-C-QA`, the one of
   whoever lends the laboratory, and add:

   | Name | Kind | Value |
   | --- | --- | --- |
   | `SONAR_ENABLED` | Environment variable | `true`. Without it, CI does not use this environment |
   | `SONAR_HOST_URL` | Environment variable | The address, such as `https://3.220.0.10.sslip.io` |
   | `SONAR_TOKEN` | Environment secret | The token of step 3 |

   One environment is enough. With more than one, CI takes the first of A, B and C whose server
   answers. To stop using one, remove its `SONAR_ENABLED`.

## Analyze mentorapredict-clients too

The same server and the **same token** serve `mentorapredict-clients`, which has its own project
here with the same quality gate. In that repository, repeat step 4 in its environments with the
same three values. Its guide is `docs/sonarqube.md` there.

On a server loaded before this, one command adds what is new. It prints a new token: replace
`SONAR_TOKEN` in **both** repositories.

```sh
sudo git -C /opt/mentora pull && sudo /opt/mentora/infra/sonarqube/start.sh
```

## Cyclomatic complexity

A function may have a complexity of 10 at most, as Checkstyle asks of the Java of services. In new
code, one above it fails the quality gate as a blocker. The limit and the rules are in
`quality-gate.json`; `configure.py` loads them in a quality profile *Mentora*, child of the built-in
one, for Java, JavaScript, TypeScript and Python.

## Sign in

| What | Where it is |
| --- | --- |
| Address | What step 3 printed, `https://<public IP>.sslip.io` |
| User | `admin` |
| Password | Each server creates its own. It is only in the server, never in Git |

To read the password, in **EC2 > the instance > Connect > Session Manager**:

```sh
sudo grep ADMIN_PASSWORD /opt/mentora/infra/sonarqube/.env
```

It is what follows the `=`. The same file says the address, in `SONAR_DOMAIN`.

- **Give each person their own account**, as `admin`, in **Administration > Security > Users >
  Create User**. With it they see the project and its findings, without access to AWS.
- **Do not change the password of `admin` in the web:** `start.sh` signs in with the one of `.env`.
  If you change it, write the new one in that file too.

## Use it

- **In CI:** job 10 of a pull request to `qa` or `main`, or the workflow *Análisis SAST* by hand, once
  it is in `main`. It fails when the quality gate is not met, or when no enabled server answers; with
  none enabled it passes without analyzing. A gate that is not met is final: no other server is asked.
- **The laboratory must be on.** The server starts with it and keeps its address.

## Change it

- Quality gate: edit `quality-gate.json`, and on the server run
  `sudo git -C /opt/mentora pull && sudo /opt/mentora/infra/sonarqube/start.sh`. It also gives a new
  token: replace `SONAR_TOKEN` in both repositories.
- A new laboratory: repeat the steps. The history of the analyses is not kept.

## Try it on your own machine

Without HTTPS, only on `localhost`:

```sh
cd infra/sonarqube
export SONAR_DB_PASSWORD=local-only SONAR_ADMIN_PASSWORD=Local-only-1234
docker compose up -d
python3 configure.py --token
```

Docker Desktop needs `vm.max_map_count=524288` in its virtual machine
(`wsl -d docker-desktop sysctl -w vm.max_map_count=524288` on Windows). Remove it all with
`docker compose down -v`.

## Limits

- Community Build keeps **one history per project**: it does not analyze branches or comment pull
  requests. Each analysis replaces the previous picture, and "new code" is what changed in the last
  30 days.
- The rest of the rules are those of the built-in profiles.
- Community Build does not follow data from the request to where it is used (taint analysis), so it
  does not find most injections.
- The image is pinned at 26.10: from 26.11 Community Build leaves out the advanced Java rules.
- The findings are listed in the summary of the run, which anyone can read in a public repository.
- The analysis runs the unit tests only, so coverage is asked of domain and application.
- The free address depends on `sslip.io` to get a certificate. With a domain, run
  `sudo SONAR_DOMAIN=sonar.example.org /opt/mentora/infra/sonarqube/start.sh`.
