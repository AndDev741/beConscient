/**
 * Holds the types in api.ts to the backend's spec. schema.d.ts is generated from
 * contract/openapi.json (npm run contract); nothing here exists at run time.
 *
 * api.ts keeps its own types because they say what the spec cannot: which fields are null, and
 * when. What tsc checks here is that every field the app reads is one the backend sends, with the
 * same kind of value, all the way down. A failure names the field: Type '".hours[].start"'
 * does not satisfy the constraint 'never'.
 */
import type * as App from './api';
import type { components } from './schema';

type Wire = components['schemas'];

/** The path of every field of C that W lacks or has with another kind of value; never when all fit. */
type Mismatch<C, W, P extends string = ''> =
  [NonNullable<W>] extends [NonNullable<C>] ? never
  // A plain value may be narrower here than in the spec: a union of literals where it says string
  : [NonNullable<C>] extends [string | number | boolean] ? ([NonNullable<C>] extends [NonNullable<W>] ? never : P)
  : [NonNullable<C>] extends [readonly (infer CI)[]]
    ? ([NonNullable<W>] extends [readonly (infer WI)[]] ? Mismatch<CI, WI, `${P}[]`> : P)
  : [NonNullable<C>] extends [object]
    ? {
        [K in keyof NonNullable<C> & string]-?: K extends keyof NonNullable<W>
          ? Mismatch<NonNullable<C>[K], NonNullable<W>[K], `${P}.${K}`>
          : `${P}.${K}`;
      }[keyof NonNullable<C> & string]
  : P;

type Fits<M extends never> = M;
type Body<F extends (...args: never[]) => unknown, I extends number> = Parameters<F>[I];
type Api = typeof App.api;

export type ContractChecks = [
  // What the backend answers
  Fits<Mismatch<App.Session, Wire['Session']>>,
  Fits<Mismatch<App.DayView, Wire['DayView']>>,
  Fits<Mismatch<App.Launcher, Wire['Launcher']>>,
  Fits<Mismatch<App.ComputerLabel, Wire['DayLabel']>>,
  Fits<Mismatch<Omit<App.ComputerLabel, 'minutes'>, Wire['ComputerLabelView']>>,
  Fits<Mismatch<App.Trends, Wire['Trends']>>,
  Fits<Mismatch<App.Category, Wire['CategoryView']>>,
  Fits<Mismatch<App.Subject, Wire['SubjectView']>>,
  Fits<Mismatch<App.Device, Wire['DeviceView']>>,
  Fits<Mismatch<App.CreatedDevice, Wire['CreatedDevice']>>,
  Fits<Mismatch<App.PairingCode, Wire['PairingCodeView']>>,
  Fits<Mismatch<App.PairingState, Wire['PairingStateView']>>,
  Fits<Mismatch<App.Settings, Wire['SettingsView']>>,
  Fits<Mismatch<App.Backstage, Wire['Backstage']>>,
  Fits<Mismatch<App.ValidationRow, Wire['ValidationRow']>>,
  Fits<Mismatch<App.Corrections, Wire['Corrections']>>,
  // What the page sends
  Fits<Mismatch<Body<Api['addComputerLabel'], 0>, Wire['ComputerLabelRequest']>>,
  Fits<Mismatch<Body<Api['redact'], 0>, Wire['RedactionRequest']>>,
  Fits<Mismatch<Body<Api['exclude'], 0>, Wire['ExclusionRequest']>>,
];
