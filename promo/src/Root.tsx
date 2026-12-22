import React from 'react';
import { Composition } from 'remotion';
import { loadFont as poppins } from '@remotion/google-fonts/Poppins';
import { loadFont as devanagari } from '@remotion/google-fonts/NotoSansDevanagari';
import { Ad, FRAMES } from './Ad';

poppins('normal', { weights: ['300', '400', '500', '600'] });
devanagari('normal', { weights: ['400', '600'] });

export const Root: React.FC = () => <Composition id="Ad" component={Ad} durationInFrames={FRAMES} fps={30} width={1080} height={1920} />;
