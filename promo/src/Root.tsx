import React from 'react';
import { Composition } from 'remotion';
import { loadFont as manrope } from '@remotion/google-fonts/Manrope';
import { loadFont as devanagari } from '@remotion/google-fonts/NotoSansDevanagari';
import { Ad, FRAMES } from './Ad';
import { Tour, TOUR_FRAMES } from './Tour';

manrope('normal', { weights: ['300', '400', '500', '600', '700', '800'] });
devanagari('normal', { weights: ['400', '600'] });

export const Root: React.FC = () => (
  <>
    <Composition id="Ad" component={Ad} durationInFrames={FRAMES} fps={30} width={1080} height={1920} />
    <Composition id="Tour" component={Tour} durationInFrames={TOUR_FRAMES} fps={30} width={1080} height={1920} />
  </>
);
