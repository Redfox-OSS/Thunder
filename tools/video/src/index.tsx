import React from 'react';
import {Composition, registerRoot} from 'remotion';
import {Film, SHORT} from './Film';
import {FPS, T} from './util';
registerRoot(() => <><Composition id="Thunder" component={Film} durationInFrames={T.duration * FPS} fps={FPS} width={1920} height={1080} defaultProps={{}} /><Composition id="ThunderShort" component={Film} durationInFrames={SHORT * FPS} fps={FPS} width={1080} height={1350} defaultProps={{tall: true}} /></>);
