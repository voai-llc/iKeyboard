import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
// Relative paths, so that the page works on a domain and in a folder such as github.io/iKeyboard.
export default defineConfig({ base: './', plugins: [react()] })
