# Connect an application to the CIABOC SSO

For developers of CIABOC applications. The SSO speaks **OpenID Connect**, so any language that has a library for it can be
connected. Nothing in the SSO has to be programmed: an administrator registers the application on a page, and you
configure your side.

After that, the SSO takes care of accounts, passwords, roles and permissions. Your application keeps its own session and
decides what each permission allows.

- [1. Register the application](#1-register-the-application)
- [2. Permissions and roles](#2-permissions-and-roles)
- [3. Sign in](#3-sign-in)
- [4. Sign out](#4-sign-out)
- [5. Addresses between servers](#5-addresses-between-servers)
- [6. Examples](#6-examples)
- [7. Check before going live](#7-check-before-going-live)

## 1. Register the application

An SSO administrator opens **Administration > Applications and roles > Connect an application**.

| Field | What to enter | Example |
|---|---|---|
| Name | Shown in the portal and on the sign-in page | Case Files |
| Client ID | How the application identifies itself. Cannot be changed later | `case-files` |
| Kind of application | *With its own server* gets a client secret. *Only in the browser or on a phone* gets none | With its own server |
| Sign-in addresses | Where the browser returns to after signing in, exactly as your application sends it | `https://files.example.lk/callback` |
| Sign-out addresses | Where the browser may return to after signing out | `https://files.example.lk/` |
| Start address | Opened from the portal: the address in your application that starts the sign-in | `https://files.example.lk/login` |
| Sign-out notification address | Called by the SSO, server to server, when a session has to end ([section 4](#4-sign-out)) | `https://files.example.lk/backchannel-logout` |

The client secret is shown once, right after saving. Put it into the settings of your application, never into its source code.

## 2. Permissions and roles

On the page of the application, define:

1. **Permissions**: what your code asks about, for example `files.view` and `files.edit`.
2. **Roles**: bundles of permissions that administrators give to people, for example *Investigator*.

Each person has one role per application, and administrators can add single permissions to it. So **check permissions in
your code, not roles**. Administrators can then create and change roles without a new version of your application.

## 3. Sign in

| Setting of the library | Value |
|---|---|
| Issuer | The address of the SSO, for example `https://192.168.1.50:9443`, without a slash at the end |
| Discovery | `<issuer>/.well-known/openid-configuration` |
| Flow | Authorization code with PKCE (`S256`). PKCE is required for every application |
| Client authentication | `client_secret_basic` or `client_secret_post`; none for applications without a secret |
| Scopes | `openid profile`, plus `email` if you need the address |

The library checks the ID token. It contains everything about the person that your application needs:

| Claim | Meaning |
|---|---|
| `sub` | Permanent ID of the account. Use this one to link the person to your own records |
| `preferred_username`, `name` | Username and full name. Both can change |
| `email` | Only with the scope `email`, and only if one was entered |
| `permissions` | Codes of all permissions in your application, from the role and given in addition |
| `roles`, `role_name` | Code of the role (a list with one entry) and its name for display |
| `sid` | ID of the session in the SSO. Keep it in your session, for signing out |

Then create your own session as usual. Do not ask the SSO again for every request, and expect no refresh token.

People without access never reach your application: the SSO tells them on its own page.

## 4. Sign out

**In your application.** End your own session, then send the browser to:

```
<issuer>/connect/logout?id_token_hint=<the ID token>&post_logout_redirect_uri=<one of the sign-out addresses>
```

This also ends the SSO session. Without it, the next person at the computer would be signed in as the previous one.

**Somewhere else.** The SSO sends a `POST` with the form field `logout_token` to your sign-out notification address when:

- the person signs out in the SSO or in another application;
- an administrator changes their access, switches the account off, or resets the password.

This is also how a changed role reaches your application: the session ends, and the next sign-in has the new permissions.
The token is a JWT, signed with the same keys as the ID token. Before using it, check:

- the signature, with the keys from `<issuer>/oauth2/jwks`;
- that the header `typ` is `logout+jwt`;
- `iss` (the issuer), `aud` (your client ID) and `exp`;
- that `events` contains `http://schemas.openid.net/event/backchannel-logout`.

With a `sid`, end the session that has this `sid`. Without one, end every session of the person in `sub`. Answer with
status 200 within five seconds, and 400 if the token is not valid. If your application cannot be reached, the SSO tries
again for 24 hours and shows the problem on the page of the application, under *Connection*.

If your application cannot offer such an address, keep its sessions short: until they end, changes made by administrators
have no effect in it.

## 5. Addresses between servers

The browser and the servers may use different addresses:

| Your application runs | It reaches the SSO at | The SSO reaches it at |
|---|---|---|
| On the same server, in Docker | `http://ciaboc-sso:9000` | `http://<alias>:<port>` |
| On another server | The public address of the SSO | Its own public address |
| On the PC of a developer | `http://localhost:9000` | `http://host.docker.internal:<port>` |

**On the same server**, join the Docker network of the SSO and give your backend a name in it:

```yaml
services:
  backend:
    networks:
      default:
      apps:
        aliases: [case-files-backend]
networks:
  apps:
    name: ciaboc-apps
    external: true
```

Only the server-to-server addresses (token, keys, user info) use `http://ciaboc-sso:9000`. The issuer and the addresses
opened by the browser stay the public ones, so set the addresses one by one instead of using discovery, as the reception does.

**On another server**, both sides need to trust the certificate of the other one if it is self-signed. The one of the SSO
can be downloaded from `<issuer>/certificate.crt`. Yours goes into the folder [certificates](../certificates/README.md) of
the SSO.

Browsers share cookies between all ports of one host. Applications on the same server name must therefore use different
cookie names, and an application that you do not fully trust needs a host name of its own.

## 6. Examples

**Spring Boot**: the reception application (branch `feature/sso-integration`) is a complete example, in
`backend/src/main/java/lk/gov/ciaboc/vms`:

| File | Shows |
|---|---|
| `config/SsoConfig.java` | Connection with PKCE, a separate address inside Docker, checking the sign-out notification |
| `config/SecurityConfig.java` | Sign-in, and which permission each address needs |
| `service/AccountService.java` | Linking the person to the records of the application |
| `web/AuthController.java` | Signing out, and receiving the sign-out notification |

**Node**: complete and tested, with `npm install express express-session openid-client jose`.

```js
import { randomBytes } from 'node:crypto'
import express from 'express'
import session from 'express-session'
import { createRemoteJWKSet, jwtVerify } from 'jose'
import * as oidc from 'openid-client'

const { SSO_URL, CLIENT_ID, CLIENT_SECRET, APP_URL, PORT } = process.env
const LOGOUT_EVENT = 'http://schemas.openid.net/event/backchannel-logout'

// http:// is for the PC of a developer only
const options = SSO_URL.startsWith('http://') ? { execute: [oidc.allowInsecureRequests] } : undefined
const sso = await oidc.discovery(new URL(SSO_URL), CLIENT_ID, CLIENT_SECRET, undefined, options)
const keys = createRemoteJWKSet(new URL(sso.serverMetadata().jwks_uri))

const store = new session.MemoryStore() // fine for one server; use a database for more
const app = express()
app.use(session({
  name: 'CASE_FILES_SESSION', secret: randomBytes(32).toString('hex'), store, resave: false, saveUninitialized: false,
  cookie: { httpOnly: true, sameSite: 'lax', secure: APP_URL.startsWith('https://') },
}))

app.get('/login', async (req, res) => {
  const verifier = oidc.randomPKCECodeVerifier()
  const state = oidc.randomState()
  const nonce = oidc.randomNonce()
  req.session.signIn = { verifier, state, nonce }
  res.redirect(oidc.buildAuthorizationUrl(sso, {
    redirect_uri: `${APP_URL}/callback`,
    scope: 'openid profile',
    code_challenge: await oidc.calculatePKCECodeChallenge(verifier),
    code_challenge_method: 'S256',
    state,
    nonce,
  }).href)
})

app.get('/callback', async (req, res) => {
  const started = req.session.signIn
  if (!started) return res.redirect('/login')
  const tokens = await oidc.authorizationCodeGrant(sso, new URL(req.originalUrl, APP_URL), {
    pkceCodeVerifier: started.verifier, expectedState: started.state, expectedNonce: started.nonce,
  })
  // A new session ID after signing in, so that one planted before cannot be used
  req.session.regenerate(() => {
    req.session.person = tokens.claims()
    req.session.idToken = tokens.id_token
    res.redirect('/')
  })
})

app.get('/logout', (req, res) => {
  const idToken = req.session.idToken
  req.session.destroy(() => res.redirect(oidc.buildEndSessionUrl(sso, {
    ...(idToken && { id_token_hint: idToken }), post_logout_redirect_uri: `${APP_URL}/`,
  }).href))
})

app.post('/backchannel-logout', express.urlencoded({ extended: false }), async (req, res) => {
  let notice
  try {
    const checks = { issuer: SSO_URL, audience: CLIENT_ID, typ: 'logout+jwt', requiredClaims: ['sub', 'exp'] }
    notice = (await jwtVerify(req.body.logout_token, keys, checks)).payload
    if (!notice.events?.[LOGOUT_EVENT]) throw new Error('not a sign-out notification')
  } catch {
    return res.sendStatus(400)
  }
  store.all((_, sessions) => {
    for (const [id, { person }] of Object.entries(sessions)) {
      if (person && (notice.sid ? person.sid === notice.sid : person.sub === notice.sub)) store.destroy(id)
    }
    res.sendStatus(200)
  })
})

/** Protects a page: 401 when not signed in, 403 without the permission. */
const needs = (permission) => (req, res, next) => {
  if (!req.session.person) return res.sendStatus(401)
  return req.session.person.permissions.includes(permission) ? next() : res.sendStatus(403)
}

app.get('/', (req, res) => {
  res.type('text').send(req.session.person ? `Welcome, ${req.session.person.name}` : 'Not signed in. Open /login')
})
app.get('/files', needs('files.view'), (req, res) => res.json([{ number: 'CF-001' }]))
app.post('/files', needs('files.edit'), (req, res) => res.sendStatus(201))

app.listen(PORT)
```

## 7. Check before going live

- [ ] Signing in works, and the application shows the right name.
- [ ] A person with a limited role gets status 403 for everything else, also when calling the address directly.
- [ ] Changing the role in the SSO ends the open session within a few seconds.
- [ ] Switching the account off does the same, and signing in is refused afterwards.
- [ ] Signing out in the application also ends the SSO session.
- [ ] *Connection* on the page of the application says "Sign-out notifications work".
- [ ] The client secret is only in the settings of the application, not in Git.
