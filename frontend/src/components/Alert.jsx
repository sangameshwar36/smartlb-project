import React from 'react';
import { AlertCircle, CheckCircle2, AlertTriangle, Info, X } from 'lucide-react';

const Alert = ({ type = 'info', message, onClose }) => {
  if (!message) return null;

  const config = {
    error: {
      bg: 'var(--danger-bg)',
      color: 'var(--danger)',
      borderColor: 'rgba(239, 68, 68, 0.25)',
      Icon: AlertCircle,
    },
    success: {
      bg: 'var(--success-bg)',
      color: 'var(--success)',
      borderColor: 'rgba(16, 185, 129, 0.25)',
      Icon: CheckCircle2,
    },
    warning: {
      bg: 'var(--warning-bg)',
      color: 'var(--warning)',
      borderColor: 'rgba(245, 158, 11, 0.25)',
      Icon: AlertTriangle,
    },
    info: {
      bg: 'rgba(6, 182, 212, 0.12)',
      color: 'var(--info)',
      borderColor: 'rgba(6, 182, 212, 0.25)',
      Icon: Info,
    },
  }[type] || {
    bg: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    borderColor: 'var(--border-color)',
    Icon: Info,
  };

  const { Icon } = config;

  return (
    <div
      style={{
        display: 'flex',
        alignItems: 'flex-start',
        gap: '10px',
        padding: '12px 14px',
        borderRadius: 'var(--radius-sm)',
        backgroundColor: config.bg,
        border: `1px solid ${config.borderColor}`,
        color: config.color,
        marginBottom: '16px',
        fontSize: '0.875rem',
      }}
    >
      <Icon size={18} style={{ flexShrink: 0, marginTop: '2px' }} />
      <div style={{ flex: 1, wordBreak: 'break-word' }}>{message}</div>
      {onClose && (
        <button
          onClick={onClose}
          style={{
            background: 'transparent',
            border: 'none',
            color: config.color,
            cursor: 'pointer',
            padding: 0,
            display: 'flex',
          }}
        >
          <X size={16} />
        </button>
      )}
    </div>
  );
};

export default Alert;
