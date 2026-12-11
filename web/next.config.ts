import type { NextConfig } from 'next';
import { PHASE_PRODUCTION_BUILD } from 'next/constants';
import { validatePublicSupabaseConfig } from './app/public-config';

const config: NextConfig = { output: 'export', trailingSlash: true, devIndicators: false };

export default function configForPhase(phase: string): NextConfig {
  if (phase === PHASE_PRODUCTION_BUILD) {
    validatePublicSupabaseConfig(
      process.env.NEXT_PUBLIC_SUPABASE_URL,
      process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY
    );
  }
  return config;
}
