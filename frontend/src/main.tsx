import { createRoot } from 'react-dom/client'
import '@fontsource-variable/manrope'
import './style.css'
import { BrowserRouter } from 'react-router-dom'
import AccountRoutes from './AccountRoutes'

createRoot(document.getElementById('root')!).render(<BrowserRouter><AccountRoutes /></BrowserRouter>)
