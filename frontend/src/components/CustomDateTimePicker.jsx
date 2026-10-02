import React, { useState, useMemo, useEffect } from 'react';
import { CalendarDaysIcon, ChevronLeftIcon, ChevronRightIcon, ClockIcon } from '@heroicons/react/24/outline';
import { motion, AnimatePresence } from 'framer-motion';

export default function CustomDateTimePicker({ value, onChange, min, label, placeholder }) {
  const [isOpen, setIsOpen] = useState(false);
  const [currentDate, setCurrentDate] = useState(new Date());
  
  const [selectedDate, setSelectedDate] = useState(null);
  const [selectedHour, setSelectedHour] = useState('12');
  const [selectedMinute, setSelectedMinute] = useState('00');

  useEffect(() => {
    if (value) {
      const d = new Date(value);
      if (!isNaN(d.getTime())) {
        setSelectedDate(d);
        setCurrentDate(d);
        setSelectedHour(d.getHours().toString().padStart(2, '0'));
        setSelectedMinute(d.getMinutes().toString().padStart(2, '0'));
      }
    } else if (min) {
      const m = new Date(min);
      if (!isNaN(m.getTime())) {
        setSelectedDate(m);
        setCurrentDate(m);
        setSelectedHour(m.getHours().toString().padStart(2, '0'));
        setSelectedMinute(m.getMinutes().toString().padStart(2, '0'));
      }
    } else {
      const now = new Date();
      setSelectedDate(now);
      setCurrentDate(now);
      setSelectedHour(now.getHours().toString().padStart(2, '0'));
      setSelectedMinute(now.getMinutes().toString().padStart(2, '0'));
    }
  }, [value, isOpen]); // Reset internal state when opened based on value

  const daysInMonth = useMemo(() => {
    const year = currentDate.getFullYear();
    const month = currentDate.getMonth();
    const date = new Date(year, month, 1);
    const days = [];
    const firstDay = date.getDay(); // 0 is Sunday
    const emptyDays = firstDay === 0 ? 6 : firstDay - 1; // Start Monday
    for (let i = 0; i < emptyDays; i++) days.push(null);
    
    while (date.getMonth() === month) {
      days.push(new Date(date));
      date.setDate(date.getDate() + 1);
    }
    return days;
  }, [currentDate]);

  const minDate = min ? new Date(min) : new Date(0);

  const handleDayClick = (d) => {
    if (!d) return;
    const minDay = new Date(minDate.getFullYear(), minDate.getMonth(), minDate.getDate());
    const targetDay = new Date(d.getFullYear(), d.getMonth(), d.getDate());
    if (targetDay < minDay) return;
    
    setSelectedDate(d);
  };

  const handleOK = () => {
    if (!selectedDate) {
      setIsOpen(false);
      return;
    }
    const finalDate = new Date(selectedDate);
    finalDate.setHours(parseInt(selectedHour, 10));
    finalDate.setMinutes(parseInt(selectedMinute, 10));
    
    if (finalDate < minDate) {
      alert("Thời gian không được nhỏ hơn giới hạn cho phép");
      return;
    }
    
    const pad = (n) => n.toString().padStart(2, '0');
    onChange(`${finalDate.getFullYear()}-${pad(finalDate.getMonth()+1)}-${pad(finalDate.getDate())}T${pad(finalDate.getHours())}:${pad(finalDate.getMinutes())}`);
    setIsOpen(false);
  };

  return (
    <div className="relative w-full">
      <label className="text-sm font-semibold text-slate-700 flex items-center gap-2 mb-2">
        <CalendarDaysIcon className="w-4 h-4 text-[#00C6DD]" /> {label}
      </label>
      <div 
        onClick={() => setIsOpen(!isOpen)}
        className={`w-full rounded-2xl px-5 py-4 transition-all glass-input-exact border cursor-pointer flex justify-between items-center ${
          isOpen ? 'bg-white border-[#00C6DD] shadow-md' : 'bg-slate-50 border-slate-200 hover:bg-white hover:border-[#00C6DD]'
        }`}
      >
        <span className={value ? 'text-slate-900 font-bold' : 'text-slate-400'}>
          {value ? new Date(value).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' }) : placeholder}
        </span>
        <CalendarDaysIcon className={`w-5 h-5 ${isOpen ? 'text-[#00C6DD]' : 'text-slate-400'}`} />
      </div>

      <AnimatePresence>
        {isOpen && (
          <motion.div 
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 10 }}
            className="absolute top-full left-0 mt-2 w-[340px] bg-white rounded-2xl shadow-2xl border border-slate-200 z-[100] overflow-hidden"
          >
            <div className="flex justify-between items-center p-4 border-b border-slate-100 bg-slate-50">
              <button 
                onClick={() => setCurrentDate(new Date(currentDate.getFullYear(), currentDate.getMonth() - 1, 1))}
                className="p-2 hover:bg-slate-200 rounded-full"
              >
                <ChevronLeftIcon className="w-5 h-5 text-slate-600" />
              </button>
              <div className="font-bold text-slate-800">
                Tháng {currentDate.getMonth() + 1} - {currentDate.getFullYear()}
              </div>
              <button 
                onClick={() => setCurrentDate(new Date(currentDate.getFullYear(), currentDate.getMonth() + 1, 1))}
                className="p-2 hover:bg-slate-200 rounded-full"
              >
                <ChevronRightIcon className="w-5 h-5 text-slate-600" />
              </button>
            </div>

            <div className="p-4">
              <div className="grid grid-cols-7 gap-1 mb-2 text-center text-xs font-semibold text-slate-400">
                <div>T2</div><div>T3</div><div>T4</div><div>T5</div><div>T6</div><div>T7</div><div>CN</div>
              </div>
              <div className="grid grid-cols-7 gap-1 text-sm">
                {daysInMonth.map((d, i) => {
                  if (!d) return <div key={i} className="aspect-square"></div>;
                  
                  const isSelected = selectedDate && d.toDateString() === selectedDate.toDateString();
                  const minDay = new Date(minDate.getFullYear(), minDate.getMonth(), minDate.getDate());
                  const isPast = d < minDay;
                  
                  return (
                    <button
                      key={i}
                      disabled={isPast}
                      onClick={() => handleDayClick(d)}
                      className={`aspect-square rounded-full flex items-center justify-center transition-all ${
                        isSelected 
                          ? 'bg-[#00C6DD] text-white font-bold shadow-md scale-110' 
                          : isPast 
                            ? 'text-slate-300 cursor-not-allowed opacity-50' 
                            : 'text-slate-700 hover:bg-slate-100 hover:scale-110 font-medium'
                      }`}
                    >
                      {d.getDate()}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="px-5 py-3 border-t border-slate-100 bg-slate-50 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <ClockIcon className="w-5 h-5 text-slate-500 shrink-0" />
                <select 
                  value={selectedHour} 
                  onChange={e => setSelectedHour(e.target.value)}
                  className="bg-white border border-slate-200 text-slate-800 font-bold rounded-lg px-2 py-1.5 outline-none focus:border-[#00C6DD] focus:ring-1 focus:ring-[#00C6DD]"
                >
                  {Array.from({length: 24}).map((_, i) => (
                    <option key={i} value={i.toString().padStart(2, '0')}>{i.toString().padStart(2, '0')}</option>
                  ))}
                </select>
                <span className="font-bold text-slate-400">:</span>
                <select 
                  value={selectedMinute} 
                  onChange={e => setSelectedMinute(e.target.value)}
                  className="bg-white border border-slate-200 text-slate-800 font-bold rounded-lg px-2 py-1.5 outline-none focus:border-[#00C6DD] focus:ring-1 focus:ring-[#00C6DD]"
                >
                  {Array.from({length: 60}).map((_, i) => (
                    <option key={i} value={i.toString().padStart(2, '0')}>{i.toString().padStart(2, '0')}</option>
                  ))}
                </select>
              </div>
            </div>

            <div className="p-4 border-t border-slate-100 flex justify-end bg-white">
              <button
                onClick={handleOK}
                className="px-8 py-2.5 bg-gradient-to-r from-[#00C6DD] to-[#00a8bb] hover:from-[#00b0c4] hover:to-[#0092a3] text-white font-bold rounded-xl transition-all shadow-md active:scale-95"
              >
                OK
              </button>
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
