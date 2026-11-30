import { fileURLToPath } from "node:url";
import path from "node:path";
import { defineConfig } from "vite";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

export default defineConfig({
  publicDir: false,
  root: __dirname,
  build: {
    emptyOutDir: true,
    lib: {
      entry: path.resolve(__dirname, "src/index.js"),
      formats: ["es"],
      fileName: () => "widgets.esm.js",
    },
    outDir: path.resolve(__dirname, "../../../../../server/java-backend/src/main/resources/static/widgets/embed"),
    rollupOptions: {
      output: {
        assetFileNames: "widgets.[ext]",
      },
    },
  },
});
