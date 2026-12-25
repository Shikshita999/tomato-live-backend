import { defineConfig, type ProxyOptions } from 'vite';
import react from '@vitejs/plugin-react';

const backendTarget = 'http://127.0.0.1:8080';

function withSafeProxyError(options: ProxyOptions): ProxyOptions {
  return {
    ...options,
    configure: (proxy) => {
      proxy.on('error', (_err, _req, res) => {
        if ('writeHead' in res && !res.headersSent) {
          res.writeHead(503, { 'Content-Type': 'application/json' });
          res.end(
            JSON.stringify({
              status: 503,
              code: 'BACKEND_UNAVAILABLE',
              message:
                'Tomato Live backend is unreachable on port 8080. Start Spring Boot with --spring.profiles.active=local.',
            })
          );
        }
      });
    },
  };
}

export default defineConfig({
  plugins: [react()],
  server: {
    host: '0.0.0.0',
    port: 5173,
    proxy: {
      '/api': withSafeProxyError({
        target: backendTarget,
        changeOrigin: true,
      }),
      '/actuator': withSafeProxyError({
        target: backendTarget,
        changeOrigin: true,
      }),
      '/swagger-ui': withSafeProxyError({
        target: backendTarget,
        changeOrigin: true,
      }),
      '/v3': withSafeProxyError({
        target: backendTarget,
        changeOrigin: true,
      }),
    },
  },
});
