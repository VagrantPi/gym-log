import { z } from 'zod'

// CSP 不允許 eval；關掉 zod 的 JIT，它就不會用 Function('') 試探而產生 CSP 違規
z.config({ jitless: true })
