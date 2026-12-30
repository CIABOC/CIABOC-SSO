FROM nginx:alpine
RUN apk add --no-cache openssl
COPY default.conf.template /etc/nginx/templates/
COPY 10-https-certificate.sh /docker-entrypoint.d/
RUN chmod +x /docker-entrypoint.d/10-https-certificate.sh
