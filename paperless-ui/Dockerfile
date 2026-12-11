FROM node:24-alpine AS build
WORKDIR /build
COPY . .
RUN --mount=type=secret,id=build_ca if [ -f /run/secrets/build_ca ]; then export NODE_EXTRA_CA_CERTS=/run/secrets/build_ca; fi; npm ci --no-audit --no-fund
RUN npm test
RUN npx ng build --configuration production

FROM nginx:alpine
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist/paperless-ui/browser /usr/share/nginx/html
EXPOSE 80
