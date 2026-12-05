import { ConnectionStatus, StaticProxyConfig, TorChainSettings } from './types';

export type ConnectionAction =
  | 'CONNECT'
  | 'HANDSHAKE_OK'
  | 'TUNNEL_ESTABLISHED'
  | 'NETWORK_DROP'
  | 'RECONNECT_OK'
  | 'DISCONNECT'
  | 'DISCONNECT_COMPLETE'
  | 'FAIL'
  | 'EMERGENCY_STOP'
  | 'RESET';

export interface ConnectionMachineState {
  status: ConnectionStatus;
  handshakeComplete: boolean;
  tunnelEstablished: boolean;
  errorMessage: string | null;
  killSwitchEngaged: boolean;
}

export const INITIAL_CONNECTION_STATE: ConnectionMachineState = {
  status: 'idle',
  handshakeComplete: false,
  tunnelEstablished: false,
  errorMessage: null,
  killSwitchEngaged: false,
};

/**
 * Strict VPN Connection State Machine.
 * Invariant: status NEVER becomes 'connected' until both handshakeComplete
 * and tunnelEstablished are true.
 */
export function transitionConnectionState(
  state: ConnectionMachineState,
  action: ConnectionAction,
  options?: { errorMessage?: string; killSwitchEnabled?: boolean }
): ConnectionMachineState {
  switch (action) {
    case 'CONNECT':
      if (state.status === 'connected' || state.status === 'connecting') return state;
      return {
        status: 'connecting',
        handshakeComplete: false,
        tunnelEstablished: false,
        errorMessage: null,
        killSwitchEngaged: Boolean(options?.killSwitchEnabled),
      };

    case 'HANDSHAKE_OK':
      if (state.status !== 'connecting' && state.status !== 'reconnecting') return state;
      return {
        ...state,
        handshakeComplete: true,
      };

    case 'TUNNEL_ESTABLISHED':
      // Never enter 'connected' unless handshake succeeded first
      if (!state.handshakeComplete) {
        return {
          status: 'error',
          handshakeComplete: false,
          tunnelEstablished: false,
          errorMessage: 'Tunnel rejected: cryptographic handshake did not complete.',
          killSwitchEngaged: Boolean(options?.killSwitchEnabled),
        };
      }
      return {
        status: 'connected',
        handshakeComplete: true,
        tunnelEstablished: true,
        errorMessage: null,
        killSwitchEngaged: false,
      };

    case 'NETWORK_DROP':
      if (state.status !== 'connected') return state;
      return {
        status: 'reconnecting',
        handshakeComplete: false,
        tunnelEstablished: false,
        errorMessage: 'Network interface changed; renegotiating tunnel...',
        killSwitchEngaged: Boolean(options?.killSwitchEnabled),
      };

    case 'RECONNECT_OK':
      if (state.status !== 'reconnecting') return state;
      return {
        status: 'connected',
        handshakeComplete: true,
        tunnelEstablished: true,
        errorMessage: null,
        killSwitchEngaged: false,
      };

    case 'DISCONNECT':
      if (state.status === 'idle' || state.status === 'disconnected') return state;
      return {
        ...state,
        status: 'disconnecting',
        tunnelEstablished: false,
      };

    case 'DISCONNECT_COMPLETE':
      return {
        status: 'disconnected',
        handshakeComplete: false,
        tunnelEstablished: false,
        errorMessage: null,
        killSwitchEngaged: false,
      };

    case 'FAIL':
      return {
        status: 'error',
        handshakeComplete: false,
        tunnelEstablished: false,
        errorMessage: options?.errorMessage || 'Tunnel negotiation failed.',
        killSwitchEngaged: Boolean(options?.killSwitchEnabled),
      };

    case 'EMERGENCY_STOP':
      return {
        status: 'disconnected',
        handshakeComplete: false,
        tunnelEstablished: false,
        errorMessage: null,
        killSwitchEngaged: true,
      };

    case 'RESET':
      return INITIAL_CONNECTION_STATE;

    default:
      return state;
  }
}

export interface TorChainValidation {
  valid: boolean;
  requiresUpstreamProxy: boolean;
  usesTor: boolean;
  staticEgressSupported: boolean;
  errors: string[];
  warnings: string[];
  hops: Array<{ id: string; label: string; detail: string; kind: 'device' | 'local' | 'tor' | 'proxy' | 'egress' | 'dest' }>;
}

export function validateTorProxyChain(
  settings: TorChainSettings,
  activeProxy: StaticProxyConfig | null
): TorChainValidation {
  const errors: string[] = [];
  const warnings: string[] = [];

  const usesTor =
    settings.mode === 'mode_a_standard_tor' ||
    settings.mode === 'mode_b_tor_static_egress' ||
    settings.mode === 'mode_d_custom_chain';

  const requiresUpstreamProxy =
    settings.mode === 'mode_b_tor_static_egress' ||
    settings.mode === 'mode_c_dedicated_static' ||
    settings.mode === 'mode_d_custom_chain';

  if (requiresUpstreamProxy && !activeProxy) {
    errors.push('Selected chain mode requires an authorized upstream proxy endpoint.');
  }

  if (
    activeProxy &&
    (settings.mode === 'mode_b_tor_static_egress' || settings.mode === 'mode_d_custom_chain') &&
    !activeProxy.reachableViaTor
  ) {
    warnings.push(
      'Upstream proxy has not yet passed reachability verification over the Tor route.'
    );
  }

  if (settings.mode === 'mode_a_standard_tor') {
    warnings.push(
      'Standard Tor exit IPs rotate dynamically and are never static; some AI services restrict known Tor exit nodes.'
    );
  }

  if (!settings.failClosed) {
    warnings.push(
      'Fail-closed protection is disabled. Enable Fail-Closed to prevent direct-route fallback if the chain drops.'
    );
  }

  if (settings.timeoutMs < 2000 || settings.timeoutMs > 60000) {
    errors.push('Connection timeout must be between 2,000 ms and 60,000 ms.');
  }

  const hops: TorChainValidation['hops'] = [
    { id: 'device', label: 'DEVICE', detail: 'MuxVPN TUN / App Isolation', kind: 'device' },
  ];

  if (settings.mode === 'mode_d_custom_chain') {
    hops.push({
      id: 'local',
      label: 'LOCAL PROXY',
      detail: settings.localProxyAddress || '127.0.0.1:10808',
      kind: 'local',
    });
  }

  if (usesTor) {
    hops.push({
      id: 'tor-entry',
      label: 'TOR ENTRY',
      detail: settings.bridgeType === 'none' ? 'Guard Relay (Arti)' : `Bridge: ${settings.bridgeType}`,
      kind: 'tor',
    });
    hops.push({
      id: 'tor-circuit',
      label: 'TOR CIRCUIT',
      detail: '3-Hop Onion Circuit',
      kind: 'tor',
    });
  }

  if (requiresUpstreamProxy && activeProxy) {
    hops.push({
      id: 'upstream',
      label: 'AUTHORIZED STATIC PROXY',
      detail: `${activeProxy.provider} (${activeProxy.type})`,
      kind: 'proxy',
    });
    hops.push({
      id: 'egress',
      label: 'FINAL EGRESS IP',
      detail: `${activeProxy.egressIp} · ${activeProxy.country}`,
      kind: 'egress',
    });
  } else {
    hops.push({
      id: 'egress',
      label: 'FINAL EGRESS IP',
      detail: usesTor ? 'Rotating Tor Exit Node' : 'Unconfigured',
      kind: 'egress',
    });
  }

  hops.push({
    id: 'dest',
    label: 'DESTINATION',
    detail: settings.dnsRouting === 'tor_remote' ? 'DNS via Tor Remote' : 'DNS via Encrypted Chain',
    kind: 'dest',
  });

  return {
    valid: errors.length === 0,
    requiresUpstreamProxy,
    usesTor,
    staticEgressSupported: requiresUpstreamProxy && Boolean(activeProxy),
    errors,
    warnings,
    hops,
  };
}
