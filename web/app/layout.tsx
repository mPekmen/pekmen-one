import type { Metadata } from 'next';
import './globals.css';
export const metadata: Metadata = { title: 'Pekmen ONE', description: 'Odak ve öğrenme çalışma alanı' };
export default function Layout({children}: Readonly<{children: React.ReactNode}>) { return <html lang="tr"><body>{children}</body></html>; }
