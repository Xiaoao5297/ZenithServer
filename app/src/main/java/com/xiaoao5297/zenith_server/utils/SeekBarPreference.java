package com.xiaoao5297.zenith_server.utils;

import android.content.*;
import android.content.res.*;
import android.util.*;
import android.view.*;
import android.widget.*;

import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.xiaoao5297.zenith_server.R;

@SuppressWarnings("WeakerAccess")
public class SeekBarPreference extends Preference implements SeekBar.OnSeekBarChangeListener
{
	private int progress;
	
	public SeekBarPreference(Context context,AttributeSet attrs)
	{
		super(context,attrs);
		setLayoutResource(R.layout.preference_seekbar);
	}
	
	@Override
	protected Object onGetDefaultValue(TypedArray a,int index)
	{
		return a.getInt(index,0);
	}
	
	private TextView valueView;
	private TextView previewView;
	private SharedPreferences.OnSharedPreferenceChangeListener prefListener;

	@Override
	public void onBindViewHolder(PreferenceViewHolder holder)
	{
		super.onBindViewHolder(holder);
		SeekBar seekbar=(SeekBar)holder.findViewById(R.id.preference_seekbar_seekbar);
		if(seekbar!=null)
		{
			seekbar.setProgress(progress);
			seekbar.setOnSeekBarChangeListener(this);
			seekbar.setMax(32);
		}
		valueView=(TextView)holder.findViewById(R.id.preference_seekbar_value);
		previewView=(TextView)holder.findViewById(R.id.preference_seekbar_preview);
		updatePreview();
		if(prefListener==null)
		{
			prefListener=(sp,key)->{if("ConsoleFont".equals(key)||"ConsoleFontSize".equals(key))updatePreview();};
			getContext().getSharedPreferences("config",0).registerOnSharedPreferenceChangeListener(prefListener);
		}
	}

	private void updatePreview()
	{
		if(valueView!=null) valueView.setText(String.valueOf(progress));
		if(previewView!=null)
		{
			previewView.setTextSize(progress);
			String fontFile=ConfigProvider.getString("ConsoleFont","default");
			if(!"default".equals(fontFile))
			{
				try
				{
					android.graphics.Typeface tf=android.graphics.Typeface.createFromAsset(
						getContext().getAssets(),"fonts/"+fontFile);
					previewView.setTypeface(tf);
				}
				catch(Exception e)
				{
					previewView.setTypeface(android.graphics.Typeface.DEFAULT);
				}
			}
			else
			{
				previewView.setTypeface(android.graphics.Typeface.DEFAULT);
			}
		}
	}

	@Override
	protected void onSetInitialValue(boolean restoreValue,Object defaultValue)
	{
		setValue(restoreValue ? getPersistedInt(progress) : (Integer)defaultValue);
	}

	@Override
	public void onProgressChanged(SeekBar seekBar,int progress,boolean fromUser)
	{
		if(!fromUser) return;
		setValue(progress);
		updatePreview();
	}
	
	@Override
	public void onStartTrackingTouch(SeekBar seekBar)
	{
		
	}
	
	@Override
	public void onStopTrackingTouch(SeekBar seekBar)
	{
		if(seekBar.getProgress()!=progress)
		{
			setValue(progress);
		}
	}
	
	public void setValue(int value)
	{
		if(shouldPersist())
		{
			persistInt(value);
		}
		if(value!=progress)
		{
			progress=value;
			notifyChanged();
		}
	}
}
