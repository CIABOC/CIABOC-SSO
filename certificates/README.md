# Certificates the SSO should trust

Usually empty. The SSO calls applications directly (server to server) when somebody signs out. If an application runs on
**another server** with a certificate it made itself, put that certificate here as `<name>.crt` and restart the SSO:

    docker compose restart sso

Applications on the same server are reached inside Docker and need nothing here.
