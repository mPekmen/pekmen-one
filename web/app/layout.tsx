import type { Metadata } from 'next';
import { GeistSans } from 'geist/font/sans';
import './globals.css';
export const metadata: Metadata = { title: 'Pekmen ONE', manifest:'/manifest.webmanifest', description: 'Odak ve öğrenme çalışma alanı' };
export default function Layout({children}: Readonly<{children: React.ReactNode}>) { return <html lang="tr" className={GeistSans.variable}><body>{children}</body></html>; }
