# Preparar GitHub, Cloudflare y Google

Todo esto es opcional y se hace una sola vez. Si no hacés alguno, ese servicio queda como hoy, con su clave. No hace falta saber programar.

Las pantallas de cada empresa pueden cambiar de lugar o de nombre. Si algo no coincide, mandale una captura a quien te ayude y no pongas nada a ojo.

## GitHub · unos 5 minutos
1. Entrá a [github.com/settings/apps/new](https://github.com/settings/apps/new) con tu cuenta.
2. **GitHub App name:** un nombre que no exista, de hasta 34 letras. Por ejemplo, «ADA» y tu apodo.
3. **Homepage URL:** es obligatoria y solo se muestra. Sirve la dirección de tu perfil de GitHub.
4. **Callback URL:** dejala vacía.
5. **Expire user authorization tokens:** dejala marcada.
6. Marcá **Enable Device Flow**. Sin esto no anda.
7. En **Webhook**, desmarcá **Active**.
8. En **Permissions**, abrí **Repository permissions** y elegí:
   - **Contents:** Read-only
   - **Issues:** Read and write
   - **Pull requests:** Read and write
   - **Actions:** Read-only
9. En **Where can this GitHub App be installed?**, dejá **Only on this account**.
10. Tocá **Create GitHub App**.
11. Copiá el **Client ID**, que empieza con «Iv». No es el «App ID» y no hace falta ningún «client secret».
12. En el menú de esa página, tocá **Install App**, elegí tu cuenta y los proyectos que ADA puede ver.
13. En ADA: Conexiones, GitHub, **Entrar con mi cuenta, sin clave**. Pegá el Client ID y tocá Guardar.

Desde ahí, conectar es escribir un código corto que ADA ya te dejó copiado.

## Cloudflare · unos 5 minutos
1. Entrá a [dash.cloudflare.com](https://dash.cloudflare.com) con tu cuenta.
2. Abrí **Manage Account** y después **OAuth clients**. Tocá crear uno.
3. Nombre: ADA. Dejalo privado: solo lo vas a usar vos.
4. Tipo: **Authorization Code**. Autenticación del cliente: **none**, porque es una app de teléfono.
5. Dirección de vuelta, tal cual: `app.ada.movil:/conectada`
6. Permisos: el de **Workers AI** y el de leer la cuenta. Ninguno más.
7. Guardá y copiá el **Client ID**.
8. En ADA: Conexiones, Cloudflare, **Entrar con mi cuenta, sin clave**. Pegá el Client ID y tocá Guardar.

**Puede no andar.** La documentación de Cloudflare no dice si acepta esa dirección de vuelta ni si ese permiso sirve para usar su IA. Si el formulario rechaza la dirección, dejalo y seguí con la clave. Si llega hasta el final, ADA hace un pedido de prueba y te dice si quedó conectado.

## Google · nada que preparar
El correo sigue con la contraseña de aplicación, como hasta ahora. Entrar con un toque obliga a sumar una biblioteca de Google a la app, y no está confirmado que alcance para leer el correo en uso personal.

## Para sacar un permiso
En ADA, Conexiones, el servicio, **Desconectar**. Se borra del teléfono en el momento. A mano:
- GitHub: [aplicaciones autorizadas](https://github.com/settings/apps/authorizations)
- Cloudflare: [autorizaciones](https://dash.cloudflare.com/?to=/profile/access-management/authorization)
- OpenRouter: [claves](https://openrouter.ai/settings/keys)
