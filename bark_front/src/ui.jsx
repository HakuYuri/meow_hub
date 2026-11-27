import React from 'react';
import { XCircle, CheckCircle, Info, AlertTriangle } from 'lucide-react';

const NOTICE_ICONS = { error: XCircle, success: CheckCircle, info: Info, warn: AlertTriangle };

export function Notice({ type = 'info', text, className = '' }) {
  const Icon = NOTICE_ICONS[type] || Info;
  return (
    <div className={`alert alert-${type} ${className}`}>
      <Icon size={16} className="flex-shrink-0 mt-0.5" />
      <span>{text}</span>
    </div>
  );
}

export function EmptyState({ icon: Icon, title, text }) {
  return (
    <div className="card py-14 px-6 text-center">
      <div className="w-12 h-12 rounded-2xl bg-slate-100 text-slate-400 flex items-center justify-center mx-auto mb-3"><Icon size={22} /></div>
      <p className="font-medium text-slate-700">{title}</p>
      {text && <p className="text-sm text-slate-400 mt-1">{text}</p>}
    </div>
  );
}

