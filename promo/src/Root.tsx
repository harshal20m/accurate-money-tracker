import React from 'react';
import { Composition } from 'remotion';
import { loadFont as poppins } from '@remotion/google-fonts/Poppins';
import { loadFont as devanagari } from '@remotion/google-fonts/NotoSansDevanagari';
import { Ad } from './Ad';

poppins('normal', { weights: ['500', '700', '800'] });
devanagari('normal', { weights: ['500', '800'] });

export const Root: React.FC = () => <Composition id="Ad" component={Ad} durationInFrames={900} fps={30} width={1080} height={1920} />;
